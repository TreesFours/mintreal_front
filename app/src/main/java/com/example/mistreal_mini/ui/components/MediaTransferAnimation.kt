package com.example.mistreal_mini.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * The "something leaves the hub / something arrives" moment for Watch
 * Hub's file sharing — pure Compose animation primitives, no new
 * dependency, no custom asset. [sendTrigger]/[receiveTrigger] are plain
 * counters: increment either from the caller (e.g. on every new
 * outgoingFileProgress start or incomingFileCompleted emission) and this
 * composable handles its own one-shot show/hide timing, so callers never
 * need to manage a "is the animation currently playing" flag themselves.
 */
@Composable
fun BoxScope.MediaTransferAnimation(sendTrigger: Int, receiveTrigger: Int) {
    var showSend by remember { mutableStateOf(false) }
    var showReceive by remember { mutableStateOf(false) }

    LaunchedEffect(sendTrigger) {
        if (sendTrigger == 0) return@LaunchedEffect
        showSend = true
        delay(900)
        showSend = false
    }
    LaunchedEffect(receiveTrigger) {
        if (receiveTrigger == 0) return@LaunchedEffect
        showReceive = true
        delay(900)
        showReceive = false
    }

    // Sending: starts centered, shrinks and slides off the right edge while
    // fading — reads as "launched out of the hub."
    AnimatedVisibility(
        visible = showSend,
        enter = scaleIn(initialScale = 1f) + fadeIn(tween(100)),
        exit = slideOutHorizontally(targetOffsetX = { it }) + scaleOut(targetScale = 0.3f) + fadeOut(tween(700)),
        modifier = Modifier.align(Alignment.Center)
    ) {
        TransferBadge(Icons.Default.CallMade, MaterialTheme.colorScheme.primary)
    }

    // Receiving: slides in from the right edge toward center, growing and
    // fading in — reads as "pulled in from outside."
    AnimatedVisibility(
        visible = showReceive,
        enter = slideInHorizontally(initialOffsetX = { it }) + scaleIn(initialScale = 0.3f) + fadeIn(tween(300)),
        exit = fadeOut(tween(400)),
        modifier = Modifier.align(Alignment.Center)
    ) {
        TransferBadge(Icons.Default.CallReceived, MaterialTheme.colorScheme.tertiary)
    }
}

@Composable
private fun TransferBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color) {
    Surface(shape = CircleShape, color = color, modifier = Modifier.size(64.dp)) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.padding(16.dp))
    }
}
