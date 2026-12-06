package com.example.mistreal_mini.ui.dashboard

import com.example.mistreal_mini.data.api.RemoteBusiness
import com.example.mistreal_mini.data.model.DiscoveryResult

/**
 * One scan (a single tag, e.g. "restaurant") at one location. Keyed by
 * "$originLabel::$category" in TacticalMapViewModel -- lets the Intel tab
 * group results as location -> tag -> hits, instead of the old single
 * global flat list that merged every location's scans together and let
 * clearing one location's tag wipe every other location's too.
 */
data class ScanResultGroup(
    val originLat: Double,
    val originLon: Double,
    val originLabel: String,
    val category: String,
    val discoveryResults: List<DiscoveryResult> = emptyList(),
    val registeredBusinesses: List<RemoteBusiness> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

data class IntelLogEntry(
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val type: String, // "PIN", "SEARCH", "CIRCLE"
    val timestamp: Long
)

data class TacticalCircle(
    val latitude: Double,
    val longitude: Double,
    val radius: Double
)

sealed class CitySearchResult {
    object Success : CitySearchResult()
    object Ambiguous : CitySearchResult()
    object NotFound : CitySearchResult()
}
