package com.example.mistreal_mini.ui.util

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.delay

/**
 * Three stream types are accepted here: "youtube" and "hls" come from the
 * moderated user-submission queue (CameraProfile.streamType, enforced
 * server-side in cameraRoutes.ts) because those are the only two confirmed
 * playable formats for that path — a YouTube embed (YoutubePlayerWebView)
 * and HLS via ExoPlayer (media3-exoplayer-hls auto-detects a .m3u8 URL).
 * "windy_image" is the real public webcams source (Windy's Webcams API,
 * webcamRoutes.ts) — these are refreshing preview images, not true video
 * streams (confirmed: Windy's own docs describe "preview images and
 * timelapses", not live HLS/MJPEG for most cameras), so this periodically
 * re-requests the same URL with caching disabled rather than playing it as
 * video. RTSP/MJPEG are deliberately not supported for the moderated queue —
 * nothing in this app can play them (confirmed: a prior hardcoded camera
 * list's RTSP entry never worked).
 */
@Composable
fun CameraStreamPlayer(streamUrl: String, streamType: String, modifier: Modifier = Modifier) {
    when (streamType) {
        "youtube" -> {
            val videoId = extractYoutubeId(streamUrl)
            if (videoId != null) {
                YoutubePlayerWebView(videoId = videoId, modifier = modifier)
            } else {
                UnplayableStreamPlaceholder(modifier)
            }
        }
        "hls" -> VideoPlayer(videoUrl = streamUrl, modifier = modifier)
        "windy_image" -> RefreshingWebcamImage(imageUrl = streamUrl, modifier = modifier)
        else -> UnplayableStreamPlaceholder(modifier)
    }
}

/**
 * Not a real live video feed — a still image that re-requests itself every
 * few seconds with caching disabled, which is how most real public webcam
 * directories present a "live" view (the image at that URL is overwritten
 * server-side on an interval). Windy's free-tier image URLs are
 * token-secured and expire after ~10 minutes; this does NOT re-fetch a
 * fresh signed URL from our backend on expiry (that would need a
 * per-camera refetch call not built this pass) — a camera viewed for that
 * long will show a stale/broken image until the screen is reloaded. Known,
 * not silently glossed over.
 */
@Composable
private fun RefreshingWebcamImage(imageUrl: String, modifier: Modifier = Modifier) {
    var refreshTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(imageUrl) {
        while (true) {
            delay(15_000)
            refreshTick++
        }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val request = remember(imageUrl, refreshTick) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.DISABLED)
            .build()
    }
    Box(modifier = modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        SubcomposeAsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            loading = { CircularProgressIndicator() },
            error = { Text("Can't load this camera right now", color = Color.White) }
        )
    }
}

@Composable
private fun UnplayableStreamPlaceholder(modifier: Modifier = Modifier) {
    Box(modifier = modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        Text("Can't play this stream", color = Color.White)
    }
}

// Mirrors FeedPostCard.kt's private extractYoutubeId exactly — not shared
// since that one's private to its own file and this regex is short enough
// not to be worth threading a new shared-util export through just for this.
private fun extractYoutubeId(url: String?): String? {
    if (url.isNullOrBlank()) return null
    val regex = "(?:youtube(?:-nocookie)?\\.com/(?:[^/]+/.+/|(?:v|e(?:mbed)?)/|.*[?&]v=)|youtu\\.be/)([^\"&?/\\s]{11})".toRegex()
    return regex.find(url)?.groupValues?.get(1) ?: if (url.length == 11) url else null
}
