package com.example.mistreal_mini.util.ar

import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import android.view.Surface
import androidx.camera.core.CameraEffect
import androidx.camera.core.ProcessingException
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.processing.OpenGlRenderer
import androidx.camera.core.processing.ShaderProvider
import androidx.core.util.Consumer
import timber.log.Timber
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The real pipeline change the sticker/overlay system structurally can't do:
 * a live GPU warp of the actual camera pixels (bulge-eyes style), not an
 * overlay drawn on top. The existing AR filters anchor emoji/tints to
 * tracked landmarks on a separate compositing layer with no access to the
 * underlying pixels (see ArStickerCatalog's FACE_SMOOTH/BEHIND_HEAD doc
 * comments) — this is a different, lower-level attachment point: a
 * CameraX SurfaceProcessor sitting directly in the Preview use case's own
 * GPU pipeline, so it actually reads and redraws every camera frame.
 *
 * Built on [OpenGlRenderer] (androidx.camera.core.processing) — the same
 * engine CameraX's own internal DefaultSurfaceProcessor uses, reused here
 * rather than hand-rolling EGL context/thread/texture-transform handling
 * from scratch, since that machinery is exactly the part most likely to go
 * subtly wrong in ways that are very hard to diagnose without a GPU trace.
 * [OpenGlRenderer] already correctly owns the GL thread, the external-OES
 * input texture, and the camera's own transform matrix; only the fragment
 * shader (the actual warp math) and the per-frame eye-position uniforms
 * below are new code.
 *
 * HONEST FLAG, not discovered later: androidx.camera.core.processing is an
 * internal CameraX package (its package-info carries @RestrictTo) — this
 * compiles and runs (Kotlin doesn't enforce that annotation; only Android
 * Lint warns on it), but it is not a documented, stability-guaranteed
 * public API. A future CameraX library bump could change or remove it
 * without a deprecation cycle. Accepted tradeoff versus writing raw EGL by
 * hand with zero ability to verify it on a real GPU from this environment.
 *
 * SECOND HONEST FLAG: this is genuinely untestable from here. A shader can
 * compile cleanly and still render upside-down, mirrored, or with the warp
 * centered in the wrong place until it's actually seen running on a phone.
 * Treat this as a first real attempt that needs your on-device eyes before
 * it's "done," not a finished feature.
 */
class FaceWarpSurfaceProcessor : SurfaceProcessor {

    private val glThread = HandlerThread("FaceWarpGL").apply { start() }
    private val glHandler = Handler(glThread.looper)
    private val glExecutor = Executor { command -> glHandler.post(command) }

    private val renderer = OpenGlRenderer()
    private var rendererInitialized = false
    private val isReleased = AtomicBoolean(false)

    private var inputSurfaceTexture: SurfaceTexture? = null
    private var inputSurface: Surface? = null
    private val outputSurfaces = mutableMapOf<Surface, SurfaceOutput>()
    private val textureTransform = FloatArray(16)

    // Updated from ArCameraViewModel's existing live face-tracking callback,
    // in normalized [0,1] texture-space coordinates. Written from whatever
    // thread ImageAnalysis calls back on, read on the GL thread each
    // render — plain @Volatile floats are enough (no multi-field atomicity
    // needed, same reasoning as this codebase's other live-tracking state,
    // e.g. ArCameraViewModel's own StateFlow updates from a background
    // analyzer thread).
    @Volatile private var leftEyeX = 0.35f
    @Volatile private var leftEyeY = 0.42f
    @Volatile private var rightEyeX = 0.65f
    @Volatile private var rightEyeY = 0.42f
    @Volatile private var warpStrength = 0f

    fun updateEyePositions(leftX: Float, leftY: Float, rightX: Float, rightY: Float) {
        leftEyeX = leftX; leftEyeY = leftY
        rightEyeX = rightX; rightEyeY = rightY
    }

    /**
     * 0 = effect fully off (passthrough). Positive = bulge/magnify ("Big
     * Eyes"); negative = pinch/shrink ("Small Eyes") — same bulgeOffset
     * math below with the pull direction flipped, not a second shader.
     */
    fun setWarpStrength(strength: Float) {
        warpStrength = strength.coerceIn(-1f, 1f)
    }

    // createFragmentShader is handed the exact sampler/texture-coordinate
    // variable names OpenGlRenderer's own vertex stage already uses, so
    // this composes into its real pipeline instead of guessing names.
    // ShaderProvider's single method is a Java `default` method, not
    // abstract -- not SAM-convertible from Kotlin, hence the explicit
    // anonymous object instead of a lambda.
    private val shaderProvider = object : ShaderProvider {
        override fun createFragmentShader(samplerVarName: String, fragCoordsVarName: String): String = """
        #extension GL_OES_EGL_image_external : require
        precision mediump float;
        uniform samplerExternalOES $samplerVarName;
        uniform vec2 uLeftEye;
        uniform vec2 uRightEye;
        uniform float uStrength;
        varying vec2 $fragCoordsVarName;

        // Local radial "bulge" around one eye point — pulls sampled UVs
        // toward the center within uRadius, sampling further out than the
        // pixel being drawn, which reads as magnification (the Snapchat
        // "big eyes" look). Returns the offset to ADD to the current eye's
        // own contribution; both eyes are summed, isolated by distance so
        // they don't bleed into each other at normal eye spacing.
        vec2 bulgeOffset(vec2 uv, vec2 center, float radius, float strength) {
            vec2 delta = uv - center;
            // Correct for the preview's aspect ratio so the bulge reads as
            // a circle, not an ellipse stretched by the frame's own W/H.
            delta.x *= 1.777778;
            float dist = length(delta);
            if (dist >= radius || dist == 0.0) return vec2(0.0);
            float normalized = dist / radius;
            // Smooth falloff to zero at the radius edge, strongest at center.
            float falloff = 1.0 - smoothstep(0.0, 1.0, normalized);
            float pull = falloff * strength * 0.35;
            vec2 dir = normalize(delta);
            dir.x /= 1.777778;
            return -dir * pull * dist;
        }

        void main() {
            vec2 uv = $fragCoordsVarName;
            if (uStrength != 0.0) {
                float radius = 0.16;
                uv += bulgeOffset(uv, uLeftEye, radius, uStrength);
                uv += bulgeOffset(uv, uRightEye, radius, uStrength);
            }
            gl_FragColor = texture2D($samplerVarName, uv);
        }
        """.trimIndent()
    }

    override fun onInputSurface(request: SurfaceRequest) {
        if (isReleased.get()) {
            request.willNotProvideSurface()
            return
        }
        glExecutor.execute {
            try {
                if (!rendererInitialized) {
                    renderer.init(request.dynamicRange, shaderProvider)
                    rendererInitialized = true
                }
                val resolution = request.resolution
                val surfaceTexture = SurfaceTexture(renderer.textureName)
                surfaceTexture.setDefaultBufferSize(resolution.width, resolution.height)
                val surface = Surface(surfaceTexture)
                inputSurfaceTexture = surfaceTexture
                inputSurface = surface

                surfaceTexture.setOnFrameAvailableListener({ st ->
                    try {
                        st.updateTexImage()
                        st.getTransformMatrix(textureTransform)
                        renderUniforms()
                        outputSurfaces.keys.forEach { outSurface ->
                            renderer.render(st.timestamp, textureTransform, outSurface)
                        }
                    } catch (e: Exception) {
                        Timber.w(e, "FaceWarpSurfaceProcessor: render failed for a frame")
                    }
                }, glHandler)

                request.provideSurface(surface, glExecutor) { result ->
                    surfaceTexture.setOnFrameAvailableListener(null)
                    surfaceTexture.release()
                    surface.release()
                    Timber.d("FaceWarpSurfaceProcessor: input surface released, result=${result.resultCode}")
                }
            } catch (e: Exception) {
                Timber.e(e, "FaceWarpSurfaceProcessor: onInputSurface failed")
            }
        }
    }

    override fun onOutputSurface(surfaceOutput: SurfaceOutput) {
        glExecutor.execute {
            if (isReleased.get()) {
                surfaceOutput.close()
                return@execute
            }
            try {
                // lateinit, not a val initializer referencing itself — the
                // close-event lambda below captures `surface` by reference
                // to this slot, and only ever runs later (async), by which
                // point the assignment just after getSurface() has long
                // since completed.
                lateinit var surface: Surface
                surface = surfaceOutput.getSurface(glExecutor, Consumer { event ->
                    if (event.eventCode == SurfaceOutput.Event.EVENT_REQUEST_CLOSE) {
                        glExecutor.execute {
                            renderer.unregisterOutputSurface(surface)
                            surfaceOutput.close()
                            outputSurfaces.remove(surface)
                        }
                    }
                })
                renderer.registerOutputSurface(surface)
                outputSurfaces[surface] = surfaceOutput
                // The warp is already fully baked into the pixels this
                // draws via OpenGlRenderer's own normal-orientation output
                // — nothing further to compose, so this is identity.
                val identity = FloatArray(16).also { android.opengl.Matrix.setIdentityM(it, 0) }
                surfaceOutput.updateTransformMatrix(identity, identity)
            } catch (e: Exception) {
                Timber.e(e, "FaceWarpSurfaceProcessor: onOutputSurface failed")
                surfaceOutput.close()
            }
        }
    }

    private fun renderUniforms() {
        // OpenGlRenderer's ShaderProvider contract compiles the shader
        // once; uniform values still need to be pushed through the
        // standard GLES20 calls against the currently-bound program each
        // frame. OpenGlRenderer doesn't expose its program handle, so this
        // relies on GLES20.glGetUniformLocation/glUniform2f working
        // against whatever program is bound at render() time (it is, since
        // render() is called synchronously right after on the same
        // thread/context, immediately below where this is invoked).
        val program = run {
            val params = IntArray(1)
            android.opengl.GLES20.glGetIntegerv(android.opengl.GLES20.GL_CURRENT_PROGRAM, params, 0)
            params[0]
        }
        if (program == 0) return
        android.opengl.GLES20.glUniform2f(android.opengl.GLES20.glGetUniformLocation(program, "uLeftEye"), leftEyeX, leftEyeY)
        android.opengl.GLES20.glUniform2f(android.opengl.GLES20.glGetUniformLocation(program, "uRightEye"), rightEyeX, rightEyeY)
        android.opengl.GLES20.glUniform1f(android.opengl.GLES20.glGetUniformLocation(program, "uStrength"), warpStrength)
    }

    fun release() {
        if (isReleased.getAndSet(true)) return
        glExecutor.execute {
            outputSurfaces.values.forEach { it.close() }
            outputSurfaces.clear()
            inputSurfaceTexture?.release()
            inputSurface?.release()
            renderer.release()
            glThread.quitSafely()
        }
    }
}

/**
 * [CameraEffect]'s own constructor is protected/abstract — this is the
 * minimal concrete subclass needed to hand a [FaceWarpSurfaceProcessor] to
 * [androidx.camera.core.UseCaseGroup.Builder.addEffect], targeting PREVIEW
 * only (not the ImageAnalysis stream face-tracking already reads from —
 * landmarks must come from the unwarped frame, or every detected position
 * would already be distorted by this same effect).
 */
class FaceWarpCameraEffect(
    private val processor: FaceWarpSurfaceProcessor,
    executor: Executor
) : CameraEffect(
    PREVIEW,
    executor,
    processor,
    Consumer<Throwable> { t -> Timber.e(t, "FaceWarpCameraEffect error") }
)
