package com.example.mistreal_mini.ui.components

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * The app's one "glassy/modern" surface treatment, originally built for the
 * AR camera screen's chrome (frosted translucent base + soft gradient
 * border + a slow light sweep) and now promoted here so Chat/Comms/Intel/
 * Market can share the exact same look rather than each screen growing its
 * own variant. [shape] defaults to a rounded rect (bars/cards) instead of
 * the camera screen's circular icon buttons — pass [CircleShape] explicitly
 * for that case.
 *
 * Real backdrop blur only kicks in on API 31+ ([Modifier.blur] is a no-op
 * below that); everything else degrades gracefully to the plain
 * tinted-glass look with no blur.
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    content: @Composable () -> Unit
) {
    val sheen by rememberInfiniteTransition(label = "glass-sheen").animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(animation = tween(3200, easing = LinearEasing)),
        label = "sheen-offset"
    )
    Box(
        modifier = modifier
            .clip(shape)
            .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(1.dp) else Modifier)
            .background(Color.Black.copy(alpha = 0.38f))
            .background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.02f))))
            .drawWithContent {
                drawContent()
                val sweepWidth = size.width * 0.7f
                val x = size.width * sheen
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.16f), Color.Transparent),
                        start = Offset(x - sweepWidth, 0f),
                        end = Offset(x, size.height)
                    )
                )
            }
            .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.04f))), shape),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
