package com.example.mistreal_mini.util

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Real media sharing (image/video) via the system share sheet — extends
 * the same Intent/chooser skeleton SocialPagerView.kt's post-share button
 * already uses (confirmed working there, but text-only: type="text/plain",
 * EXTRA_TEXT only). This adds EXTRA_STREAM + a real mime type + read-URI
 * grant so a connected social app, Mistreal's own share target, or any
 * other installed app can actually receive the file.
 */
object ShareUtil {
    fun shareMedia(context: Context, uri: Uri, isVideo: Boolean, caption: String? = null) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (isVideo) "video/mp4" else "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            if (!caption.isNullOrBlank()) putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share via"))
    }
}
