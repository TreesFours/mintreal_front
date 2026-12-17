package com.example.mistreal_mini.data

import android.net.Uri

/**
 * A plain transient holder, not a nav-route param — content:// Uris and
 * arbitrary shared text don't survive being encoded into a navigation
 * route string cleanly, and this only ever has exactly one consumer
 * (DispatchCenterView, read once right after MainActivity routes a real
 * ACTION_SEND intent there). Deliberately its own standalone file, not
 * threaded through five composable signatures, so this one small piece
 * stays independently fixable later without touching anything else.
 */
object IncomingShareHolder {
    var text: String? = null
    var attachmentUri: Uri? = null

    fun consume(): Pair<String?, Uri?> {
        val result = text to attachmentUri
        text = null
        attachmentUri = null
        return result
    }
}
