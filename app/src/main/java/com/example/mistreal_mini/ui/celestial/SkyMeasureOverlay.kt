package com.example.mistreal_mini.ui.celestial

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.example.mistreal_mini.util.SkyMath

/**
 * Default horizontal field of view assumed for the back camera -- typical
 * for a phone's main lens. No per-device Camera2 calibration in v1; if the
 * reticle placement looks off on a given device, this constant is the
 * thing to revisit (flagged in the plan as a known approximation).
 */
const val ASSUMED_HORIZONTAL_FOV_DEGREES = 65f

/**
 * Same shape as ArStickerOverlay.kt -- a plain Canvas drawn on top of the
 * live CameraX PreviewView, anchored by device orientation + a simple
 * pinhole-camera projection instead of ML Kit face tracking.
 */
@Composable
fun SkyMeasureOverlay(
    deviceAzimuth: Float,
    devicePitch: Float,
    anchorPoint: SkyPoint?,
    pointA: SkyPoint?,
    pointB: SkyPoint?,
    accentColorHex: String,
    unit: String,
    scalePerDegree: Float,
    modifier: Modifier = Modifier
) {
    val accent = try { Color(android.graphics.Color.parseColor(accentColorHex)) } catch (e: Exception) { Color.Cyan }

    Canvas(modifier = modifier) {
        val pxPerDegree = size.width / ASSUMED_HORIZONTAL_FOV_DEGREES
        val centerX = size.width / 2f
        val centerY = size.height / 2f

        fun screenPositionOf(point: SkyPoint): Offset {
            var deltaAz = point.azimuth - deviceAzimuth
            // Shortest angular path -- without this, a point at azimuth 2
            // while the device points at 359 would offset by -357 instead
            // of +3, flinging the reticle off to the wrong side of the screen.
            if (deltaAz > 180f) deltaAz -= 360f
            if (deltaAz < -180f) deltaAz += 360f
            val deltaEl = point.elevation - devicePitch
            return Offset(centerX + deltaAz * pxPerDegree, centerY - deltaEl * pxPerDegree)
        }

        fun drawReticle(point: SkyPoint, color: Color) {
            val pos = screenPositionOf(point)
            drawCircle(color = color, radius = 18f, center = pos, style = Stroke(width = 4f))
            drawLine(color = color, start = pos.copy(x = pos.x - 28f), end = pos.copy(x = pos.x + 28f), strokeWidth = 3f)
            drawLine(color = color, start = pos.copy(y = pos.y - 28f), end = pos.copy(y = pos.y + 28f), strokeWidth = 3f)
            drawContext.canvas.nativeCanvas.drawText(
                point.label,
                pos.x + 24f,
                pos.y - 24f,
                Paint().apply { this.color = color.toArgb(); textSize = 32f; isAntiAlias = true }
            )
        }

        anchorPoint?.let { drawReticle(it, accent) }
        pointA?.takeIf { it != anchorPoint }?.let { drawReticle(it, Color.White) }
        pointB?.let { drawReticle(it, Color.White) }

        val from = anchorPoint ?: pointA
        val to = pointB
        if (from != null && to != null) {
            val fromPos = screenPositionOf(from)
            val toPos = screenPositionOf(to)
            drawLine(color = accent, start = fromPos, end = toPos, strokeWidth = 4f)

            val separation = SkyMath.angularSeparation(from.azimuth, from.elevation, to.azimuth, to.elevation)
            val label = "${SkyMath.formatAngular(separation)}  ${SkyMath.relatableDistance(separation, scalePerDegree, unit)}"
            val midX = (fromPos.x + toPos.x) / 2f
            val midY = (fromPos.y + toPos.y) / 2f
            drawContext.canvas.nativeCanvas.drawText(
                label,
                midX,
                midY,
                Paint().apply { color = accent.toArgb(); textSize = 36f; isAntiAlias = true; isFakeBoldText = true }
            )
        }
    }
}
