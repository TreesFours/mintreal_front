package com.example.mistreal_mini.util

import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

/**
 * JPL Horizons (astroService.ts, everything else Celestial tracks) is
 * solar-system-only -- it has no data for anything outside it, so a real
 * black hole/galaxy/nebula can't be added the same way Sun/planets/moons
 * are. But these objects' sky coordinates (RA/Dec, J2000) are effectively
 * fixed on human timescales, so their live altitude/azimuth for a given
 * observer and moment CAN be computed directly with standard spherical
 * astronomy math -- no network call, no API key, just lat/lon + current time.
 */
data class DeepSkyObject(
    val id: String,
    val name: String,
    val category: String, // "BLACK_HOLE", "GALAXY", "NEBULA", "STAR_CLUSTER"
    val raHours: Double,
    val decDegrees: Double,
    val description: String,
    val distEarth: String
)

object DeepSkyCatalog {
    val objects = listOf(
        DeepSkyObject(
            "sgr_a_star", "Sagittarius A*", "BLACK_HOLE", 17.7611, -29.0078,
            "The supermassive black hole at the center of the Milky Way.", "~26,000 ly"
        ),
        DeepSkyObject(
            "m31", "Andromeda Galaxy", "GALAXY", 0.7123, 41.2692,
            "The nearest large spiral galaxy to the Milky Way, on a slow collision course with it.", "~2.5 million ly"
        ),
        DeepSkyObject(
            "m42", "Orion Nebula", "NEBULA", 5.5881, -5.3911,
            "A stellar nursery visible to the naked eye in Orion's sword, forming new stars.", "~1,344 ly"
        ),
        DeepSkyObject(
            "m45", "Pleiades", "STAR_CLUSTER", 3.7900, 24.1167,
            "An open star cluster of hot young stars, also known as the Seven Sisters.", "~444 ly"
        ),
        DeepSkyObject(
            "m57", "Ring Nebula", "NEBULA", 18.8931, 33.0292,
            "A planetary nebula -- the glowing shell cast off by a dying Sun-like star.", "~2,570 ly"
        )
    )

    /**
     * RA/Dec (J2000, fixed) -> live altitude (elevation) and azimuth for an
     * observer at (latDegrees, lonDegrees) right now. Standard Greenwich
     * Mean Sidereal Time + hour-angle conversion (accurate to well under an
     * arcminute over centuries -- far more precision than this UI needs).
     * Returns (elevationDegrees, azimuthDegrees).
     */
    fun computeAltAz(
        raHours: Double,
        decDegrees: Double,
        latDegrees: Double,
        lonDegrees: Double,
        epochMillis: Long = System.currentTimeMillis()
    ): Pair<Float, Float> {
        val jd = 2440587.5 + epochMillis / 86400000.0
        val d = jd - 2451545.0

        var gmstDeg = (280.46061837 + 360.98564736629 * d) % 360.0
        if (gmstDeg < 0) gmstDeg += 360.0

        var lstDeg = (gmstDeg + lonDegrees) % 360.0
        if (lstDeg < 0) lstDeg += 360.0

        val raDeg = raHours * 15.0
        var hourAngleDeg = (lstDeg - raDeg) % 360.0
        if (hourAngleDeg < 0) hourAngleDeg += 360.0

        val latRad = Math.toRadians(latDegrees)
        val decRad = Math.toRadians(decDegrees)
        val haRad = Math.toRadians(hourAngleDeg)

        val sinAlt = sin(decRad) * sin(latRad) + cos(decRad) * cos(latRad) * cos(haRad)
        val altRad = asin(sinAlt.coerceIn(-1.0, 1.0))

        val cosAz = (sin(decRad) - sin(altRad) * sin(latRad)) / (cos(altRad) * cos(latRad))
        var azDeg = Math.toDegrees(acos(cosAz.coerceIn(-1.0, 1.0)))
        if (sin(haRad) > 0) azDeg = 360.0 - azDeg

        return Math.toDegrees(altRad).toFloat() to azDeg.toFloat()
    }

    fun compassLabel(azimuthDegrees: Float): String = when {
        azimuthDegrees >= 337.5 || azimuthDegrees < 22.5 -> "N"
        azimuthDegrees < 67.5 -> "NE"
        azimuthDegrees < 112.5 -> "E"
        azimuthDegrees < 157.5 -> "SE"
        azimuthDegrees < 202.5 -> "S"
        azimuthDegrees < 247.5 -> "SW"
        azimuthDegrees < 292.5 -> "W"
        else -> "NW"
    }
}
