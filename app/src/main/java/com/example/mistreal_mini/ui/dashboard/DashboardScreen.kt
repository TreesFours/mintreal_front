/** 🛡️ AI SYSTEM PROTOCOL 🛡️
 * SOURCE OF TRUTH: master_system_map.artifact.md
 * 
 * 🚀 FUNCTIONAL PIPELINE:
 * [Input]  <- Real-time feeds (News, Socials, Weather, Orbitals) from Repositories
 * [Process] <- Orchestrates multi-tab intelligence display and dispatch actions
 * [Output] -> Renders tactical dashboard UI; triggers social posts or map search
 */
package com.example.mistreal_mini.ui.dashboard

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.mistreal_mini.data.api.Article
import com.example.mistreal_mini.ui.chat.ChatViewModel
import com.example.mistreal_mini.ui.chat.components.InteractionMode
import com.example.mistreal_mini.ui.util.AiInsightPopup
import com.example.mistreal_mini.ui.dashboard.components.*
import com.example.mistreal_mini.ui.dashboard.components.dispatch.DispatchCenterView
import com.example.mistreal_mini.ui.dashboard.components.social.SocialPagerView
import com.example.mistreal_mini.service.VoiceService
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import android.content.Intent
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onBack: () -> Unit,
    // Name, not a raw index — see Routes.dashboard()'s doc comment for why.
    startTab: String? = null,
    onDmClick: () -> Unit = {},
    onMyProfileClick: () -> Unit = {},
    onHealthClick: () -> Unit = {},
    onAuthorProfileClick: (String) -> Unit = {},
    // Business marker popups on the map's "Open Profile" button -- same
    // signature as MarketScreen's own onViewOwnerProfile.
    onViewOwnerProfile: (ownerDeviceId: String, ownerName: String?, ownerPhotoUrl: String?, businessId: String?) -> Unit = { _, _, _, _ -> },
    onOpenAiRender: () -> Unit = {},
    onAdvertiseClick: () -> Unit = {},
    onOpenGames: () -> Unit = {},
    onOpenMarket: () -> Unit = {},
    onOpenWatchHub: () -> Unit = {},
    onOpenChat: () -> Unit = {},
    onOpenLibrarySearch: () -> Unit = {},
    onOpenBrowser: (String) -> Unit = {},
    // World Cams already has a real entry point on the bottom bar's REELS
    // tab (tab index 2, see bottomBar below) — this top-bar slot was a
    // redundant second door to the exact same dialog, repurposed as a
    // blank/generic browser launch instead (Routes.browser() with no url ->
    // defaults to a Google search/address bar, same as BrowserScreen's own
    // empty-input fallback).
    onOpenBlankBrowser: () -> Unit = {},
    onOpenPlayer: () -> Unit = {},
    onOpenSettings: (section: String?) -> Unit = {},
    onOpenSkyMeasure: (bodyId: String?, bodyName: String?) -> Unit = { _, _ -> },
    onOpenNeeds: () -> Unit = {},
    onOpenVideoEditor: () -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel(),
    feedViewModel: FeedViewModel = hiltViewModel(),
    mapViewModel: TacticalMapViewModel = hiltViewModel(),
    celestialViewModel: CelestialViewModel = hiltViewModel(),
    chatViewModel: ChatViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val deviceId = com.example.mistreal_mini.util.DeviceIdProvider(context).deviceId
    
    var selectedArticle by remember { mutableStateOf<Article?>(null) }
    var insightContext by remember { mutableStateOf<String?>(null) }
    var insightSourcePost by remember { mutableStateOf<com.example.mistreal_mini.data.model.SocialPost?>(null) }
    var showInsightPopup by remember { mutableStateOf(false) }

    // Quick voice-ask — lighter alternative to AiInsightPopup's full sheet,
    // see ui/util/QuickVoiceAskDialog.kt + AiReplyBubble.kt.
    var showQuickVoiceAsk by remember { mutableStateOf(false) }
    var showVoiceReplyBubble by remember { mutableStateOf(false) }
    var voiceReplyText by remember { mutableStateOf<String?>(null) }
    var isAwaitingVoiceReply by remember { mutableStateOf(false) }

    LaunchedEffect(chatViewModel.isLoading.value, isAwaitingVoiceReply) {
        if (isAwaitingVoiceReply && !chatViewModel.isLoading.value) {
            voiceReplyText = chatViewModel.messages.lastOrNull { it.role == "assistant" }?.content
            isAwaitingVoiceReply = false
        }
    }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showMapPopup by remember { mutableStateOf(false) }
    var showFullSolarSystem by remember { mutableStateOf(false) }
    var showLiveCamerasDialog by remember { mutableStateOf(false) }

    val weather by viewModel.weather
    val unreadCount by viewModel.unreadMessagesCount
    val isLoading by viewModel.isLoading
    val orientation by viewModel.orientation
    val bearing by viewModel.bearing
    val compassSupported by viewModel.compassSupported
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // 📸 Media Tool Logic
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success && cameraUri != null) {
            chatViewModel.addPendingAttachment(cameraUri!!)
        }
    }

    BackHandler(enabled = showMapPopup || showFullSolarSystem || selectedArticle != null) {
        when {
            showMapPopup -> showMapPopup = false
            showFullSolarSystem -> showFullSolarSystem = false
            selectedArticle != null -> selectedArticle = null
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loadDashboardData(deviceId)
        feedViewModel.loadFeed(deviceId)
        celestialViewModel.fetchCelestialData()
        chatViewModel.fetchAvailablePlatforms()
    }

    // Was fetched exactly once, in the effect above -- could sit stale
    // (including the precipitation ETA) for the entire time the user
    // stayed on the Dashboard. Real weather/forecast data doesn't change
    // fast enough to need more than this.
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(15 * 60 * 1000L)
            viewModel.refreshWeather()
        }
    }

    LaunchedEffect(Unit) {
        feedViewModel.errorEvents.collect { message ->
            snackbarHostState.showSnackbar(message, withDismissAction = true)
        }
    }

    val currentPersona by viewModel.currentPersona.collectAsStateWithLifecycle(initialValue = "Shadow")
    val isArchitectMode = currentPersona.contains("Architect", ignoreCase = true)
    // Shared by both the TabRow and the content `when` below so a tab's
    // index is computed in exactly one place, not re-derived twice and
    // risking drift between them.
    val socialIndex = if (isArchitectMode) 3 else 2
    val dispatchIndex = socialIndex + 1

    // Resolves once per nav-in — a name ("reels"/"map"/"dispatch"), not a raw
    // index, since socialIndex/dispatchIndex shift under Architect mode and
    // only this screen knows that mapping. Guarded so a later persona change
    // mid-session doesn't yank the user back to a tab they've since left.
    var hasAppliedStartTab by remember { mutableStateOf(false) }
    LaunchedEffect(startTab, socialIndex, dispatchIndex) {
        if (!hasAppliedStartTab && startTab != null) {
            // "reels" now means the public live-cam/world-cam Reels pager
            // (CamerasTabView), not the Social feed — the bottom bar's
            // REELS icon was pointing at the wrong destination. "social"
            // stays its own separate value for whatever still wants the
            // actual Social tab directly.
            if (startTab == "cameras" || startTab == "reels") {
                showLiveCamerasDialog = true
            }
            selectedTab = when (startTab) {
                "map" -> 1
                "social" -> socialIndex
                "dispatch" -> dispatchIndex
                else -> selectedTab
            }
            hasAppliedStartTab = true
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    com.example.mistreal_mini.ui.components.ThinkingTreeIcon(size = 28.dp)
                },
                actions = {
                    // Replaces the full-width "Celestial Intelligence Dashboard"
                    // card that used to sit in the feed itself, taking real
                    // scroll space for what was just a link every time Intel
                    // was open.
                    IconButton(onClick = { showFullSolarSystem = true }) {
                        Icon(Icons.Default.NightsStay, "Celestial Intelligence", tint = MaterialTheme.colorScheme.primary)
                    }
                    // One entry point for every camera-based health tool
                    // (heart rate shipped; posture + skin timeline next) --
                    // placed right next to Celestial since they're both
                    // "quick lookup" tools, not something buried in Settings.
                    IconButton(onClick = onHealthClick) {
                        Icon(Icons.Default.Favorite, "Health Tools", tint = Color(0xFFE53935))
                    }
                    IconButton(onClick = onOpenBlankBrowser) {
                        Icon(Icons.Default.Public, "Open Browser", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onMyProfileClick) {
                        Icon(Icons.Default.Person, "My Profile")
                    }
                    IconButton(onClick = onDmClick) {
                        BadgedBox(badge = { 
                            if (unreadCount > 0) {
                                Badge { Text(unreadCount.toString()) } 
                            }
                        }) {
                            Icon(Icons.Default.Chat, "Direct Messages")
                        }
                    }
                }
            )
        },
        bottomBar = {
            // Hidden specifically on the INTEL tab (tab 0) — that's
            // "Intelligence," and this 5-button row sitting underneath it
            // read as confusing/out of place there. It's now the other 4
            // destination screens' own job to carry this row (GamesListScreen,
            // MarketScreen, WatchHostScreen, ChatScreen) — Dashboard still
            // shows it on its own other internal tabs (Map/Dispatch). REELS
            // opens the Cameras world-cam dialog now, not a Dashboard tab,
            // so it has no `selectedTab` index of its own to highlight.
            if (selectedTab != 0) {
                com.example.mistreal_mini.ui.chat.components.InstagramStyleBottomBar(
                    selectedTab = if (showLiveCamerasDialog) 2 else -1,
                    onTabSelected = { tab ->
                        when (tab) {
                            0 -> onOpenGames()
                            1 -> onOpenMarket()
                            2 -> showLiveCamerasDialog = true
                            3 -> onOpenWatchHub()
                            4 -> onOpenChat()
                        }
                    }
                )
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.RssFeed, contentDescription = "Intel", modifier = Modifier.size(18.dp)) },
                    text = { Text("INTEL", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Map, contentDescription = "Map", modifier = Modifier.size(18.dp)) },
                    text = { Text("MAP", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                )
                if (isArchitectMode) {
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Default.Architecture, contentDescription = "Design", modifier = Modifier.size(18.dp)) },
                        text = { Text("DESIGN", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                }
                Tab(
                    selected = selectedTab == socialIndex,
                    onClick = { selectedTab = socialIndex },
                    icon = {
                        BadgedBox(badge = {
                            val socialCount = feedViewModel.socialPosts.size
                            if (socialCount > 0) {
                                Badge { Text(socialCount.toString()) }
                            }
                        }) {
                            Icon(Icons.Default.Public, contentDescription = "Social Slider", modifier = Modifier.size(18.dp))
                        }
                    },
                    text = { Text("SOCIAL", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                )
                Tab(
                    selected = selectedTab == dispatchIndex,
                    onClick = { selectedTab = dispatchIndex },
                    icon = { Icon(Icons.Default.BroadcastOnPersonal, contentDescription = "Broadcast Deck", modifier = Modifier.size(18.dp)) },
                    text = { Text("COMMS", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                when {
                    selectedTab == 0 -> IntelligenceFeedView(
                        weather = weather,
                        orientation = orientation,
                        bearing = bearing,
                        articles = feedViewModel.newsArticles,
                        onArticleClick = { selectedArticle = it },
                        onAskAi = {
                            insightContext = it
                            showInsightPopup = true
                        },
                        onVoiceAsk = { showQuickVoiceAsk = true },
                        onPinClick = { feedViewModel.togglePin(it) },
                        onReadAloud = { text, _ -> chatViewModel.readAloud(text) },
                        chatViewModel = chatViewModel,
                        dashboardViewModel = viewModel,
                        snackbarHostState = snackbarHostState,
                        onRefresh = { feedViewModel.loadFeed(deviceId, forceRefresh = true) },
                        onOrbitalClick = { showFullSolarSystem = true },
                        onSearchLibraryClick = onOpenLibrarySearch,
                        onOpenBrowser = onOpenBrowser,
                        onOpenPlayer = onOpenPlayer,
                        onOpenVideoEditor = onOpenVideoEditor
                    )
                    selectedTab == 1 -> InteractiveMapView(
                        location = weather?.location ?: "Sector Unknown",
                        onClose = { selectedTab = 0 },
                        onOpenAiRender = onOpenAiRender,
                        viewModel = chatViewModel,
                        dashboardViewModel = viewModel,
                        mapViewModel = mapViewModel,
                        celestialViewModel = celestialViewModel,
                        snackbarHostState = snackbarHostState,
                        startInSpaceMode = false,
                        onOpenBrowser = onOpenBrowser,
                        onViewOwnerProfile = onViewOwnerProfile
                    )
                    isArchitectMode && selectedTab == 2 -> {
                        ArchitectureDesignView(
                            chatViewModel = chatViewModel,
                            snackbarHostState = snackbarHostState
                        )
                    }
                    selectedTab == socialIndex -> SocialPagerView(
                        posts = feedViewModel.socialPosts,
                        onPostClick = {},
                        onAiClick = { post, content ->
                            insightContext = "SOCIAL_INTEL:\n$content\n\nAnalyze this post for potential leads or threats."
                            insightSourcePost = post
                            showInsightPopup = true
                        },
                        chatViewModel = chatViewModel,
                        feedViewModel = feedViewModel,
                        deviceId = deviceId,
                        isLoading = feedViewModel.isLoading.value,
                        onAuthorClick = onAuthorProfileClick,
                        onVoiceAsk = { showQuickVoiceAsk = true },
                        onOpenSettings = { onOpenSettings("SOCIAL") }
                    )
                    selectedTab == dispatchIndex -> DispatchCenterView(
                        deviceId = deviceId,
                        connectedSocials = chatViewModel.availablePlatforms.filter { it.isConnected }.map { it.id.lowercase() },
                        onPostToSocial = { _, platform, type, content, mistrealOnly, mediaBase64, mediaMimeType, shareToCommunity ->
                            feedViewModel.postToSocial(
                                deviceId, platform, type, content, mistrealOnly = mistrealOnly,
                                mediaBase64 = mediaBase64, mediaMimeType = mediaMimeType,
                                shareToCommunity = shareToCommunity
                            )
                        },
                        onPostMultiPlatform = { _, content, platforms, mediaBase64, mediaMimeType ->
                            feedViewModel.postMultiPlatform(deviceId, content, platforms, mediaBase64, mediaMimeType)
                        },
                        ownPosts = feedViewModel.ownPosts,
                        onLoadOwnPosts = { feedViewModel.loadOwnPosts(deviceId) },
                        aggregatedComments = feedViewModel.aggregatedComments,
                        isLoadingComments = feedViewModel.isLoadingComments.value,
                        onLoadComments = { postId -> feedViewModel.loadAggregatedComments(postId, deviceId) },
                        onAddComment = { postId, text -> feedViewModel.addPostComment(postId, deviceId, text) },
                        onAdvertiseClick = onAdvertiseClick,
                        onOpenNeeds = onOpenNeeds,
                        snackbarHostState = snackbarHostState
                    )
                }

                if (isLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter))
                }

                if (showVoiceReplyBubble) {
                    com.example.mistreal_mini.ui.util.AiReplyBubble(
                        isLoading = isAwaitingVoiceReply,
                        replyText = voiceReplyText,
                        onReadAloud = { voiceReplyText?.let { chatViewModel.readAloud(it) } },
                        onDismiss = { showVoiceReplyBubble = false; voiceReplyText = null },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
                    )
                }
            }
        }
    }

    if (showFullSolarSystem) {
        DisposableEffect(Unit) {
            celestialViewModel.startAutoRefresh()
            onDispose { celestialViewModel.stopAutoRefresh() }
        }
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showFullSolarSystem = false }) { Icon(Icons.Default.ArrowBack, "Back") }
                    Text("ORBITAL INTELLIGENCE", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                }
                Spacer(modifier = Modifier.height(24.dp))
                CelestialLedger(
                    trackedObjects = celestialViewModel.trackedObjects,
                    onRefresh = { celestialViewModel.fetchCelestialData() },
                    chatViewModel = chatViewModel,
                    deviceBearing = if (compassSupported) bearing else null,
                    onAskAi = {
                        insightContext = it
                        showInsightPopup = true
                    },
                    onOpenSkyMeasure = onOpenSkyMeasure,
                    onOpenBrowser = onOpenBrowser
                )
            }
        }
    }

    if (viewModel.isCalibrationWizardVisible.value) {
        val calibrationProgress = viewModel.calibrationProgress.value
        AlertDialog(
            onDismissRequest = { viewModel.toggleCalibrationWizard(false) },
            title = { Text("Precision Calibration") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Rotate device in figure-8 path", fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(20.dp))
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            progress = { calibrationProgress },
                            modifier = Modifier.size(100.dp),
                            strokeWidth = 8.dp
                        )
                        Icon(Icons.Default.Sync, null, modifier = Modifier.size(40.dp).graphicsLayer { rotationZ = calibrationProgress * 360 * 5 })
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(if (calibrationProgress < 1f) "CONTINUE MOTION..." else "VERIFIED", fontWeight = FontWeight.Black, color = if (calibrationProgress < 1f) Color.Yellow else Color.Green)
                }
            },
            confirmButton = { Button(onClick = { viewModel.toggleCalibrationWizard(false) }, enabled = calibrationProgress >= 1f) { Text("COMPLETE") } }
        )
    }

    if (showLiveCamerasDialog) {
        // Previously opened EarthCamOverlay here — a fully hardcoded,
        // non-functional mock (fake PTZ joystick, placeholder stream URLs
        // that were never confirmed live, a "connect drone by IP" field
        // with no real connection logic). The real, backend-driven live-cam
        // discovery feed (CamerasTabView/CamerasViewModel, submitted camera
        // profiles reviewed and served from cameraRoutes.ts) previously only
        // lived as a tab buried inside this screen's internal TabRow, which
        // didn't belong there — this is its new home, matching the original
        // "reachable near the Intelligence button" placement. EarthCamOverlay
        // itself is left in place, just unused, pending a decision on whether
        // to build it for real or delete it outright.
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showLiveCamerasDialog = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, top = 8.dp)) {
                        IconButton(onClick = { showLiveCamerasDialog = false }) { Icon(Icons.Default.ArrowBack, "Back") }
                        Text("WORLD CAMS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                    }
                    CamerasTabView(snackbarHostState = snackbarHostState)
                }
            }
        }
    }

    if (selectedArticle != null) {
        NewsDetailScreen(article = selectedArticle!!, onBack = { selectedArticle = null }, onOpenBrowser = onOpenBrowser)
    }

    if (showInsightPopup) {
        AiInsightPopup(
            contextText = insightContext ?: "",
            onClose = { showInsightPopup = false; insightSourcePost = null },
            viewModel = chatViewModel,
            sourcePost = insightSourcePost
        )
    }

    if (showQuickVoiceAsk) {
        com.example.mistreal_mini.ui.util.QuickVoiceAskDialog(
            viewModel = chatViewModel,
            onDismiss = { showQuickVoiceAsk = false },
            onSent = {
                showQuickVoiceAsk = false
                voiceReplyText = null
                isAwaitingVoiceReply = true
                showVoiceReplyBubble = true
            }
        )
    }
}
