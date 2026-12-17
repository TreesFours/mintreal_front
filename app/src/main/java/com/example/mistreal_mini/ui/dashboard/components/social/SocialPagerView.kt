package com.example.mistreal_mini.ui.dashboard.components.social

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mistreal_mini.data.model.SocialPost
import com.example.mistreal_mini.ui.chat.ChatViewModel
import com.example.mistreal_mini.ui.dashboard.FeedViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SocialPagerView(
    posts: List<SocialPost>,
    onPostClick: (SocialPost) -> Unit,
    onAiClick: (SocialPost, String) -> Unit,
    chatViewModel: ChatViewModel,
    feedViewModel: FeedViewModel,
    deviceId: String,
    isLoading: Boolean = false,
    onAuthorClick: (String) -> Unit = {},
    onVoiceAsk: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.End
        ) {
            // Player button removed from here -- it already lives in the
            // Intelligence tab's top bar, and having it in both places was
            // confusing/redundant (same destination, two different doors).
            IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, contentDescription = "Social settings") }
        }
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(modifier = Modifier.size(48.dp), strokeWidth = 4.dp)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("SCANNING ENCRYPTED FEEDS...", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                }
            }
        } else if (posts.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
                Text("No social intelligence found in this sector.", color = Color.Gray)
            }
        } else {
            val pagerState = rememberPagerState(pageCount = { posts.size })
            val coroutineScope = rememberCoroutineScope()
            val context = LocalContext.current

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp),
                pageSpacing = 16.dp
            ) { page ->
                val post = posts[page]
                FeedPostCard(
                    post = post,
                    isActive = pagerState.currentPage == page,
                    onAiClick = { onAiClick(post, post.content) },
                    onReadAloud = { text -> chatViewModel.readAloud(text) },
                    onLikeClick = { feedViewModel.toggleLike(deviceId, post) },
                    onBookmarkClick = { feedViewModel.toggleBookmark(post) },
                    onFollowClick = { currentlyFollowing, onResult ->
                        feedViewModel.toggleFollow(deviceId, post.platform, post.author, currentlyFollowing, onResult)
                    },
                    onSendComment = { text ->
                        coroutineScope.launch { feedViewModel.postToSocial(deviceId, post.platform, "comment", text, post.id) }
                    },
                    // Was routed through onPostClick, which every real call
                    // site wires to a plain no-op {} -- the button looked
                    // wired but genuinely did nothing. A real Android share
                    // sheet instead, same as every other "share" action
                    // elsewhere in this app.
                    onShareClick = {
                        val shareText = "${post.content}\n\nvia Mistreal"
                        val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(android.content.Intent.createChooser(sendIntent, "Share post via"))
                    },
                    onAuthorClick = { post.authorDeviceId?.let { onAuthorClick(it) } },
                    onVoiceAsk = onVoiceAsk
                )
            }

            // Tactical Mini-Map Navigation
            TimelineMiniMap(
                posts = posts,
                currentIndex = pagerState.currentPage,
                onIndexSelected = { index ->
                    coroutineScope.launch { pagerState.animateScrollToPage(index) }
                }
            )
        }
    }
}
