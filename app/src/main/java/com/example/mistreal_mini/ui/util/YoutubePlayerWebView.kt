package com.example.mistreal_mini.ui.util

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import timber.log.Timber

/**
 * The only ToS-compliant way to play a YouTube video in this app — YouTube's
 * Data API never hands back a direct streamable URL (and scraping one would
 * violate their terms), so this loads the official IFrame Player embed
 * instead of routing through ExoPlayer/FeedVideoPlayer like a normal video.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YoutubePlayerWebView(videoId: String, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                settings.javaScriptEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                // The IFrame player's own internal config/state loading
                // relies on localStorage — without this it fails for some
                // videos (Shorts especially) with a generic "video player
                // configuration error" overlay, which reads like an app bug
                // but is really just a missing WebView setting.
                settings.domStorageEnabled = true
                // The two settings that fixed this exact class of bug twice
                // already this session (InteractiveMapView's main map,
                // DisasterAlertCard's mini-map) -- databaseEnabled plus a
                // real browser UA, since the IFrame player's own internal
                // state can depend on both and the stock WebView UA string
                // gets a degraded experience from some embed hosts.
                settings.databaseEnabled = true
                settings.userAgentString = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36 MistrealApp/1.0"
                webChromeClient = WebChromeClient()
                // There was previously no WebViewClient at all here -- any
                // load failure (and this embed gets reloaded from scratch on
                // every pager swipe, see FeedPostCard.kt's isActive gating)
                // just left a dead/blank WebView with zero visibility or
                // recovery. One retry covers the common transient case
                // (a reload racing the swipe animation); repeated failures
                // are logged instead of silently retried forever.
                var hasRetried = false
                webViewClient = object : WebViewClient() {
                    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                        Timber.tag("YoutubePlayerWebView").w("Load error for $videoId: ${error?.description}")
                        if (request?.isForMainFrame == true && !hasRetried) {
                            hasRetried = true
                            view?.reload()
                        }
                    }
                }
                // mediaPlaybackRequiresUserGesture=false above is an Android
                // WebView-level setting — the underlying Chromium engine still
                // enforces its own autoplay policy for audible content inside
                // the loaded page regardless, which silently blocked unmuted
                // autoplay here and left the embed showing a frozen first
                // frame (read as "can't play it directly"). Muted autoplay is
                // universally allowed; the embed's own controls let the user
                // unmute with one tap.
                loadUrl("https://www.youtube.com/embed/$videoId?autoplay=1&playsinline=1&mute=1")
            }
        }
    )
}
