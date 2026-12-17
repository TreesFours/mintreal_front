package com.example.mistreal_mini.ui.dashboard.components.social

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.mistreal_mini.data.model.PlatformCapabilityRegistry
import com.example.mistreal_mini.data.model.SocialPost
import com.example.mistreal_mini.ui.util.FeedVideoPlayer

/**
 * Platform/type-aware replacement for the old StrategicIntelligenceCard. Media
 * posts (story/reel/video) get a full-bleed background with an overlay caption and
 * a floating right-edge action rail; plain text/link posts keep a conventional card
 * body. Comments always render in a translucent panel that slides up over the
 * content rather than pushing/covering it in-line.
 */
@Composable
fun FeedPostCard(
    post: SocialPost,
    isActive: Boolean,
    onAiClick: () -> Unit,
    onVoiceAsk: () -> Unit = {},
    onReadAloud: (String) -> Unit,
    onLikeClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    onFollowClick: (currentlyFollowing: Boolean, onResult: (Boolean) -> Unit) -> Unit,
    onSendComment: (String) -> Unit,
    onShareClick: () -> Unit,
    onAuthorClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val capabilities = remember(post.platform) { PlatformCapabilityRegistry.forPlatform(post.platform) }
    var showComments by remember { mutableStateOf(false) }
    var isFollowing by remember(post.id) { mutableStateOf(false) }

    val brandColor = try {
        Color(android.graphics.Color.parseColor(post.platformColor))
    } catch (e: Exception) {
        MaterialTheme.colorScheme.primary
    }

    val isMediaPost = post.type.lowercase() in setOf("story", "reel") || !post.videoUrl.isNullOrEmpty() || post.platform == "youtube"

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(vertical = 16.dp)
            .clip(RoundedCornerShape(24.dp))
    ) {
        val wasFollowing = isFollowing
        val followClickHandler: () -> Unit = {
            isFollowing = !wasFollowing // optimistic flip
            onFollowClick(wasFollowing) { confirmed -> isFollowing = confirmed }
        }

        if (isMediaPost) {
            MediaPostBody(post, isActive, brandColor, capabilities, isFollowing, onFollowClick = followClickHandler, onAuthorClick = onAuthorClick)
        } else {
            TextPostBody(post, brandColor, capabilities, isFollowing, onAiClick, onReadAloud, onFollowClick = followClickHandler, onAuthorClick = onAuthorClick)
        }

        // Right-edge action rail — common to every post type.
        ActionRail(
            post = post,
            capabilities = capabilities,
            onLikeClick = onLikeClick,
            onCommentClick = { showComments = true },
            onBookmarkClick = onBookmarkClick,
            onShareClick = onShareClick,
            onAiClick = onAiClick,
            onVoiceAsk = onVoiceAsk,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)
        )

        if (capabilities.supportsComments) {
            CommentsSidePanel(
                visible = showComments,
                comments = post.comments ?: emptyList(),
                platformIcon = post.platformIcon,
                platformDisplayName = post.fetchDisplayName(),
                onDismiss = { showComments = false },
                onReply = onSendComment
            )
        }
    }
}

/**
 * One post that went out to several platforms at once used to show up as N
 * separate duplicate cards (see zernioAdapter.ts::fetchFeed) — now it's a
 * single merged card, with this as the only visible trace that it reached
 * more than one place. Renders nothing when [platforms] is null/≤1, which
 * is the common case (a normal single-platform post).
 */
@Composable
private fun MultiPlatformCountBadge(platforms: List<String>?) {
    if (platforms == null || platforms.size <= 1) return
    Spacer(Modifier.width(2.dp))
    Text(
        "+${platforms.size - 1}",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.secondary
    )
}

private fun extractYoutubeId(url: String?): String? {
    if (url.isNullOrBlank()) return null
    if (url.startsWith("youtube://")) return url.removePrefix("youtube://")
    val regex = "(?:youtube(?:-nocookie)?\\.com/(?:[^/]+/.+/|(?:v|e(?:mbed)?)/|.*[?&]v=)|youtu\\.be/)([^\"&?/\\s]{11})".toRegex()
    return regex.find(url)?.groupValues?.get(1) ?: if (url.length == 11) url else null
}

@Composable
private fun BoxScope.MediaPostBody(
    post: SocialPost,
    isActive: Boolean,
    brandColor: Color,
    capabilities: com.example.mistreal_mini.data.model.PlatformCapabilities,
    isFollowing: Boolean,
    onFollowClick: () -> Unit,
    onAuthorClick: () -> Unit = {}
) {
    val youtubeId = remember(post.sourceUrl, post.videoUrl) {
        extractYoutubeId(post.sourceUrl) ?: extractYoutubeId(post.videoUrl)
    }

    if (post.platform.lowercase() == "youtube" || youtubeId != null) {
        if (!youtubeId.isNullOrBlank()) {
            // Was composed unconditionally regardless of isActive, unlike
            // FeedVideoPlayer below -- every neighboring page a HorizontalPager
            // pre-composes for smooth scrolling got its own live WebView
            // loading and autoplaying off-screen, and every swipe destroyed
            // and recreated the WebView from scratch (full iframe reload, no
            // state retention) with no loading/error UI in between. That's
            // the likely cause of "sometimes doesn't show" -- gate it the
            // same way CamerasTabView.kt already does for its own players:
            // only the page the pager has actually settled on gets a real
            // WebView instance.
            if (isActive) {
                com.example.mistreal_mini.ui.util.YoutubePlayerWebView(
                    videoId = youtubeId,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (!post.imageUrl.isNullOrEmpty()) {
                AsyncImage(
                    model = post.imageUrl,
                    contentDescription = post.content,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(Modifier.fillMaxSize().background(Color.Black))
            }
        } else if (!post.imageUrl.isNullOrEmpty()) {
            AsyncImage(
                model = post.imageUrl,
                contentDescription = post.content,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(Modifier.fillMaxSize().background(Color.Black))
        }
    } else if (!post.videoUrl.isNullOrEmpty()) {
        FeedVideoPlayer(
            videoUrl = post.videoUrl,
            isActive = isActive,
            modifier = Modifier.fillMaxSize()
        )
    } else if (!post.imageUrl.isNullOrEmpty()) {
        AsyncImage(
            model = post.imageUrl,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(Modifier.fillMaxSize().background(Color.Black))
    }

    // Bottom scrim + caption overlay, reel/story style.
    Box(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))
                )
            )
            .padding(16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth(0.8f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(post.platformIcon, fontSize = 16.sp)
                MultiPlatformCountBadge(post.platforms)
                Spacer(Modifier.width(8.dp))
                Text(
                    post.author,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = if (post.authorDeviceId != null) Modifier.clickable { onAuthorClick() } else Modifier
                )
                if (capabilities.supportsFollow) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isFollowing) "FOLLOWING" else "FOLLOW",
                        color = if (isFollowing) Color.White.copy(alpha = 0.6f) else brandColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.clickable { onFollowClick() }
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                when (post.type.lowercase()) {
                    "story" -> "STORY"
                    "reel" -> "REEL"
                    else -> post.fetchDisplayName()
                },
                color = brandColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black
            )
            if (post.content.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(post.content, color = Color.White, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun TextPostBody(
    post: SocialPost,
    brandColor: Color,
    capabilities: com.example.mistreal_mini.data.model.PlatformCapabilities,
    isFollowing: Boolean,
    onAiClick: () -> Unit,
    onReadAloud: (String) -> Unit,
    onFollowClick: () -> Unit,
    onAuthorClick: () -> Unit = {}
) {
    val scrollState = rememberScrollState()
    Card(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, brandColor.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp)
                .padding(end = 48.dp) // leave room for the floating action rail
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape).background(brandColor.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(post.platformIcon, fontSize = 18.sp)
                }
                MultiPlatformCountBadge(post.platforms)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    val label = when (post.type.lowercase()) {
                        "message", "dm" -> "DIRECT SIGNAL"
                        "comment" -> "FEEDBACK LOOP"
                        else -> "INTELLIGENCE REPORT"
                    }
                    // maxLines/overflow on both: when this Row's available
                    // width gets squeezed (narrow device, split-screen ad
                    // layout, or a wide MultiPlatformCountBadge for a post
                    // connected to many platforms), Text's default behavior
                    // wraps at word boundaries -- with so little width left,
                    // that degraded into near-per-character wrapping down
                    // the card instead of just clipping with an ellipsis.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall,
                            color = brandColor,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (post.isCommunityPost) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "· via Mistreal",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            post.author,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (post.authorDeviceId != null) Modifier.clickable { onAuthorClick() } else Modifier
                        )
                        if (capabilities.supportsFollow) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (isFollowing) "FOLLOWING" else "FOLLOW",
                                color = if (isFollowing) Color.Gray else brandColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.clickable(onClick = onFollowClick)
                            )
                        }
                    }
                    Text("${post.fetchDisplayName()} • ${post.getRelativeTime()}", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                }
                // Was a second button doing the exact same onAiClick as the
                // action rail's own Psychology icon below -- not two
                // different features, just the same one placed twice.
                // Removed here, kept in the rail where every other action
                // icon lives.
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(post.content, style = MaterialTheme.typography.bodyLarge)

            if (!post.imageUrl.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                AsyncImage(
                    model = post.imageUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp).clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Crop
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onAiClick,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = brandColor.copy(alpha = 0.85f))
            ) {
                Icon(Icons.Default.Psychology, null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("DRAFT AI RESPONSE", fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = { onReadAloud(post.content) }) {
                Icon(Icons.Default.VolumeUp, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("READ ALOUD", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ActionRail(
    post: SocialPost,
    capabilities: com.example.mistreal_mini.data.model.PlatformCapabilities,
    onLikeClick: () -> Unit,
    onCommentClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    onShareClick: () -> Unit,
    onAiClick: () -> Unit,
    onVoiceAsk: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        if (capabilities.supportsLike) {
            var showReactionPicker by remember { mutableStateOf(false) }
            Box {
                RailButton(
                    icon = if (post.isLikedByUser) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    tint = if (post.isLikedByUser) Color.Red else Color.White,
                    label = (post.likes ?: 0).toString(),
                    onClick = onLikeClick,
                    onLongClick = { showReactionPicker = true }
                )
                if (showReactionPicker) {
                    ReactionPickerPopup(
                        onReactionSelected = { reaction ->
                            showReactionPicker = false
                            onLikeClick()
                        },
                        onDismiss = { showReactionPicker = false }
                    )
                }
            }
        }
        if (capabilities.supportsComments) {
            RailButton(
                icon = Icons.Default.Comment,
                tint = Color.White,
                label = (post.commentsCount ?: 0).toString(),
                onClick = onCommentClick
            )
        }
        RailButton(
            icon = if (post.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
            tint = Color.White,
            label = null,
            onClick = onBookmarkClick
        )
        RailButton(
            icon = Icons.Default.Share,
            tint = Color.White,
            label = null,
            onClick = onShareClick
        )
        RailButton(
            icon = Icons.Default.Psychology,
            tint = Color.White,
            label = null,
            onClick = onAiClick
        )
        // Quick voice question — lighter than the full AI-analysis popup,
        // see ui/util/QuickVoiceAskDialog.kt.
        RailButton(
            icon = Icons.Default.Mic,
            tint = Color.White,
            label = null,
            onClick = onVoiceAsk
        )
    }
}

@Composable
private fun RailButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    label: String?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onClick() },
                        onLongPress = { onLongClick?.invoke() }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(26.dp))
        }
        if (label != null) {
            Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun ReactionPickerPopup(
    onReactionSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val reactions = listOf("❤️", "🔥", "😆", "😮", "😢", "😡", "🎯", "🛡️", "🧠")
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 8.dp
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                reactions.forEach { emoji ->
                    Text(
                        emoji,
                        fontSize = 24.sp,
                        modifier = Modifier.clickable { onReactionSelected(emoji) }
                    )
                }
            }
        }
    }
}
