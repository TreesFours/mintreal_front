package com.example.mistreal_mini.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A completed or cancelled turn-by-turn navigation session -- distinct from
 * SavedIntelEntity (user-curated pins/shapes) and LocationHistoryEntity (a
 * flat log of searches). This is specifically a trip: two endpoints, how
 * long it actually took, and the path walked/driven.
 */
@Entity(tableName = "navigation_history")
data class NavigationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val startLat: Double,
    val startLon: Double,
    val startLabel: String,
    val destLat: Double,
    val destLon: Double,
    val destLabel: String,
    val startedAt: Long,
    val endedAt: Long,
    val durationSeconds: Long,
    val distanceMeters: Double, // OSRM's original estimate, from onRouteComputed
    val pathJson: String? = null, // Gson list of {lat, lon, timestamp} breadcrumbs
    val outcome: String, // "ARRIVED" | "CANCELLED"
    val timestamp: Long = System.currentTimeMillis()
)
