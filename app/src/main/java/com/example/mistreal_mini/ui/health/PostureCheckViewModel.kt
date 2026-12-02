package com.example.mistreal_mini.ui.health

import androidx.camera.core.ImageProxy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import com.google.mlkit.vision.pose.PoseDetection
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.abs

enum class ShoulderStatus { UNKNOWN, LEVEL, LEFT_HIGHER, RIGHT_HIGHER }
enum class HeadStatus { UNKNOWN, NEUTRAL, FORWARD }

/**
 * Posture feedback from a single front-facing camera, not a clinical
 * assessment — see DisclaimerText in the screen. Two checks, each with a
 * real (if rough) basis:
 *
 * - Shoulder level: compares left/right shoulder Y, scaled by shoulder
 *   width so it works regardless of distance from the camera.
 * - Forward head: ML Kit's pose landmarks carry a 3D position where z is
 *   depth relative to the hip midpoint (smaller/more negative = closer to
 *   the camera) — a head pushed forward relative to the shoulders shows up
 *   as the ears having a noticeably smaller z than the shoulders, which is
 *   measurable even face-on. This is NOT the same as a side-profile
 *   assessment a physio would do, just the one signal a single front
 *   camera can actually give.
 *
 * Status only updates after STABLE_FRAMES consecutive frames agree, so a
 * momentary bad pose-detection frame doesn't flicker the displayed result.
 */
@HiltViewModel
class PostureCheckViewModel @Inject constructor() : ViewModel() {

    companion object {
        private const val STABLE_FRAMES = 5
        private const val SHOULDER_LEVEL_THRESHOLD = 0.12f
        private const val FORWARD_HEAD_THRESHOLD = 0.18f
    }

    private val detector = PoseDetection.getClient(
        PoseDetectorOptions.Builder()
            .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
            .build()
    )

    var shoulderStatus by mutableStateOf(ShoulderStatus.UNKNOWN)
        private set
    var headStatus by mutableStateOf(HeadStatus.UNKNOWN)
        private set
    var personDetected by mutableStateOf(false)
        private set

    private var pendingShoulder: ShoulderStatus? = null
    private var pendingShoulderCount = 0
    private var pendingHead: HeadStatus? = null
    private var pendingHeadCount = 0
    private var isProcessing = false

    @androidx.camera.core.ExperimentalGetImage
    fun onFrame(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null || isProcessing) {
            imageProxy.close()
            return
        }
        isProcessing = true
        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        detector.process(inputImage)
            .addOnSuccessListener { pose -> handlePose(pose) }
            .addOnCompleteListener {
                isProcessing = false
                imageProxy.close()
            }
    }

    private fun handlePose(pose: Pose) {
        val leftShoulder = pose.getPoseLandmark(PoseLandmark.LEFT_SHOULDER)
        val rightShoulder = pose.getPoseLandmark(PoseLandmark.RIGHT_SHOULDER)
        val leftEar = pose.getPoseLandmark(PoseLandmark.LEFT_EAR)
        val rightEar = pose.getPoseLandmark(PoseLandmark.RIGHT_EAR)

        if (leftShoulder == null || rightShoulder == null) {
            personDetected = false
            return
        }
        personDetected = true

        val shoulderWidth = abs(leftShoulder.position.x - rightShoulder.position.x).coerceAtLeast(1f)
        val shoulderYDiff = (leftShoulder.position.y - rightShoulder.position.y) / shoulderWidth
        val shoulderResult = when {
            abs(shoulderYDiff) < SHOULDER_LEVEL_THRESHOLD -> ShoulderStatus.LEVEL
            shoulderYDiff < 0 -> ShoulderStatus.LEFT_HIGHER
            else -> ShoulderStatus.RIGHT_HIGHER
        }
        debounceShoulder(shoulderResult)

        if (leftEar != null && rightEar != null) {
            val shoulderZ = (leftShoulder.position3D.z + rightShoulder.position3D.z) / 2f
            val earZ = (leftEar.position3D.z + rightEar.position3D.z) / 2f
            // Ear noticeably closer to the camera than the shoulders, scaled
            // by shoulder width so it's distance-from-camera independent.
            val forwardAmount = (shoulderZ - earZ) / shoulderWidth
            val headResult = if (forwardAmount > FORWARD_HEAD_THRESHOLD) HeadStatus.FORWARD else HeadStatus.NEUTRAL
            debounceHead(headResult)
        }
    }

    private fun debounceShoulder(result: ShoulderStatus) {
        if (result == pendingShoulder) {
            pendingShoulderCount++
        } else {
            pendingShoulder = result
            pendingShoulderCount = 1
        }
        if (pendingShoulderCount >= STABLE_FRAMES) shoulderStatus = result
    }

    private fun debounceHead(result: HeadStatus) {
        if (result == pendingHead) {
            pendingHeadCount++
        } else {
            pendingHead = result
            pendingHeadCount = 1
        }
        if (pendingHeadCount >= STABLE_FRAMES) headStatus = result
    }

    override fun onCleared() {
        super.onCleared()
        detector.close()
    }
}
