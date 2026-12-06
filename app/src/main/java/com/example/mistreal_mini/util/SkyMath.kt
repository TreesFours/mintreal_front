package com.example.mistreal_mini.util

import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Real angular separation between two sky positions, plus a clearly-labeled
 * relatable-distance analogy derived from it. There's no real linear
 * distance between two bodies as seen in the sky (they're at wildly
 * different distances from Earth) -- only the apparent angle between them
 * is physically meaningful, so that's the one real number here; everything
 * in meters/feet/miles is an explicit "if you held a ruler up" analogy, not
 * a measurement, and is labeled as such everywhere it's shown.
 */
object SkyMath {

    /**
     * Great-circle angular distance between (az1,el1) and (az2,el2), in
     * degrees. Treats azimuth/elevation like longitude/latitude on the
     * celestial sphere -- the same spherical-law-of-cosines shape as
     * great-circle distance on Earth, just on the sky instead.
     */
    fun angularSeparation(az1: Float, el1: Float, az2: Float, el2: Float): Float {
        val el1Rad = Math.toRadians(el1.toDouble())
        val el2Rad = Math.toRadians(el2.toDouble())
        val deltaAzRad = Math.toRadians((az1 - az2).toDouble())
        val cosC = (sin(el1Rad) * sin(el2Rad) + cos(el1Rad) * cos(el2Rad) * cos(deltaAzRad))
            .coerceIn(-1.0, 1.0)
        return Math.toDegrees(acos(cosC)).toFloat()
    }

    /** e.g. "4.2° (252')" -- degrees plus arcminutes, the real physical measurement. */
    fun formatAngular(degrees: Float): String {
        val arcMinutes = (degrees * 60).roundToInt()
        return "%.1f° (%d')".format(degrees, arcMinutes)
    }

    /**
     * Relatable analogy only -- scalePerDegree is user-configurable
     * (SettingsSection("SKY MEASURE")), not a physical constant. Always
     * suffixed "(analogy)" so it's never mistaken for a real distance.
     */
    fun relatableDistance(degrees: Float, scalePerDegree: Float, unit: String): String {
        val value = degrees * scalePerDegree
        return "~%.1f%s (analogy)".format(value, unit)
    }
}
