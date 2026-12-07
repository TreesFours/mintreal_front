package com.example.mistreal_mini.util

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import com.example.mistreal_mini.data.model.SocialPost

/**
 * The Player screen was only ever showing curated YouTube videos -- the
 * actual ask was a player that shows everything already on the phone
 * (video + audio), with YouTube as one more source alongside that, not the
 * only one. Reuses SocialPost as the shared list-item shape (same as the
 * YouTube entries, see InfoRepository.getYoutubeVideos) so both sources
 * render through the exact same PlayerScreen list and tap handling.
 */
object LocalMediaScanner {

    private fun formatDuration(ms: Long): String {
        val totalSeconds = ms / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "%d:%02d".format(minutes, seconds)
    }

    fun scanLocalVideos(context: Context): List<SocialPost> {
        val results = mutableListOf<SocialPost>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION
        )
        context.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            projection, null, null,
            "${MediaStore.Video.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol) ?: "Video"
                val duration = cursor.getLong(durationCol)
                val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                results.add(
                    SocialPost(
                        id = "local_video_$id",
                        platform = "local_video",
                        author = "On this phone",
                        content = "$name  [${formatDuration(duration)}]",
                        timestamp = "",
                        type = "post",
                        sourceUrl = uri.toString(),
                        platformIcon = "🎬",
                        platformColor = "#4CAF50",
                        platformDisplayName = "Local Video"
                    )
                )
            }
        }
        return results
    }

    fun scanLocalAudio(context: Context): List<SocialPost> {
        val results = mutableListOf<SocialPost>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.IS_MUSIC
        )
        // Was filtered to IS_MUSIC != 0 -- many real audio files (voice
        // recordings, anything transferred without full ID3 tagging) never
        // get that flag set by the system's media scanner and were being
        // silently excluded entirely, which is why "no music" showed up
        // even on a device that clearly had audio files on it. This is a
        // general player, not strictly a tagged-music library, so show
        // everything MediaStore considers audio.
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection, null, null,
            "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol) ?: "Audio"
                val artist = cursor.getString(artistCol) ?: "Unknown artist"
                val duration = cursor.getLong(durationCol)
                val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                results.add(
                    SocialPost(
                        id = "local_audio_$id",
                        platform = "local_audio",
                        author = artist,
                        content = "$name  [${formatDuration(duration)}]",
                        timestamp = "",
                        type = "post",
                        sourceUrl = uri.toString(),
                        platformIcon = "🎵",
                        platformColor = "#9C27B0",
                        platformDisplayName = "Local Audio"
                    )
                )
            }
        }
        return results
    }
}
