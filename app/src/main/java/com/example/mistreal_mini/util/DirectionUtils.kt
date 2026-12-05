package com.example.mistreal_mini.util

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared "which way do I turn" math, used both for a map pin (bearing to a
 * lat/lon) and a celestial body (azimuth is already computed server-side).
 * astroService.ts's relativeToMoon does conceptually the same comparison but
 * subtracts the two angles without normalizing first, so it misbehaves near
 * the 0°/360° seam (e.g. 350° vs 10° reads as a ~340° difference instead of
 * the real ~20°). normalizeAngleDiff fixes that by wrapping into (-180, 180]
 * before anything buckets on it.
 */
object DirectionUtils {

    /** Initial great-circle bearing from (lat1,lon1) to (lat2,lon2), in degrees [0, 360). */
    fun bearingBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val deltaLambda = Math.toRadians(lon2 - lon1)
        val y = sin(deltaLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(deltaLambda)
        val thetaDegrees = Math.toDegrees(atan2(y, x))
        return ((thetaDegrees + 360.0) % 360.0).toFloat()
    }

    /** Wraps an angle difference into (-180, 180] so comparisons near the 0°/360° seam are correct. */
    private fun normalizeAngleDiff(angle: Float): Float {
        var a = angle % 360f
        if (a > 180f) a -= 360f
        if (a <= -180f) a += 360f
        return a
    }

    /**
     * Human label for where [targetAzimuth] sits relative to [deviceBearing]
     * (both compass degrees, 0 = north). deviceBearing is magnetic north from
     * the rotation-vector sensor (SensorRepository) — a rough indicator, not
     * true-north-corrected, same caveat as the raw compass readout elsewhere.
     */
    fun relativeDirectionLabel(deviceBearing: Float, targetAzimuth: Float): String {
        val diff = normalizeAngleDiff(targetAzimuth - deviceBearing)
        return when {
            diff > -22.5f && diff <= 22.5f -> "straight ahead"
            diff > 22.5f && diff <= 67.5f -> "ahead, to your right"
            diff > 67.5f && diff <= 112.5f -> "to your right"
            diff > 112.5f && diff <= 157.5f -> "behind, to your right"
            diff > -67.5f && diff <= -22.5f -> "ahead, to your left"
            diff > -112.5f && diff <= -67.5f -> "to your left"
            diff > -157.5f && diff <= -112.5f -> "behind, to your left"
            else -> "behind you"
        }
    }
}
