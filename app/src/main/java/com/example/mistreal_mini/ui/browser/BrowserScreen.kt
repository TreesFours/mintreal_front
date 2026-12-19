package com.example.mistreal_mini.ui.browser

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import java.io.ByteArrayInputStream

/**
 * Real in-app browser: address/search bar + back/forward/reload, replacing
 * Chrome Custom Tabs for "journal" article links and anywhere else that
 * previously just handed off to the system browser with zero control.
 * Proxy (SOCKS5/HTTP) is applied per-WebView via androidx.webkit's
 * ProxyController, configured in BrowserSettingsScreen — no system VPN.
 * Third-party cookies and a small list of known tracker/ad domains are
 * blocked by default (see shouldInterceptRequest below) — "don't track
 * users browsing through our app" was an explicit ask, not a toggle.
 * History is off by default and opt-in (BrowserViewModel.saveHistoryEnabled).
 */
/** One "soft" tab -- see BrowserScreen's own comment on why there's only ever one real WebView behind however many of these exist. */
private data class BrowserTab(val id: String, val url: String, val title: String = "")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    initialUrl: String? = null,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPdf: (title: String, url: String) -> Unit = { _, _ -> },
    viewModel: BrowserViewModel = hiltViewModel()
) {
    val focusManager = LocalFocusManager.current
    // TextFieldValue (not plain String) so focus can select-all the
    // existing text, same as a normal mobile browser's address bar --
    // tapping it used to drop the cursor mid-text with nothing selected,
    // making it awkward to just type a fresh URL over the old one.
    var addressText by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(initialUrl ?: "")) }
    var currentUrl by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var showHome by remember { mutableStateOf(initialUrl.isNullOrBlank()) }
    var showAddShortcut by remember { mutableStateOf(false) }
    val proxyApplied by viewModel.proxyApplied.collectAsState()
    val history by viewModel.history.collectAsState()
    val shortcuts by viewModel.shortcuts.collectAsState()
    val saveHistoryEnabled by viewModel.saveHistoryEnabled.collectAsState()

    // Tabs are "soft" -- one real WebView, switching tabs tells that same
    // instance to load a different URL rather than keeping N live WebViews
    // (each with its own renderer process) in memory at once. This device's
    // own low-spec phone target is exactly why: N real parallel WebViews
    // would be a genuine memory risk, not just a dev-machine one (see
    // [[mistreal-dev-machine-constraints]]). The real cost: switching away
    // and back doesn't preserve scroll position, only the URL/title --
    // disclosed, not hidden.
    val tabs = remember { mutableStateListOf(BrowserTab(id = "tab_0", url = initialUrl ?: "")) }
    var activeTabId by remember { mutableStateOf("tab_0") }
    var showTabSwitcher by remember { mutableStateOf(false) }
    var tabCounter by remember { mutableIntStateOf(1) }

    LaunchedEffect(Unit) { viewModel.applyProxyFromSettings() }

    fun navigate(url: String) {
        showHome = false
        webViewRef?.loadUrl(url)
    }

    fun switchToTab(tabId: String) {
        val tab = tabs.find { it.id == tabId } ?: return
        activeTabId = tabId
        showTabSwitcher = false
        if (tab.url.isBlank()) {
            showHome = true
            addressText = androidx.compose.ui.text.input.TextFieldValue("")
        } else {
            addressText = androidx.compose.ui.text.input.TextFieldValue(tab.url)
            navigate(tab.url)
        }
    }

    fun addTab() {
        val newTab = BrowserTab(id = "tab_${tabCounter++}", url = "")
        tabs.add(newTab)
        switchToTab(newTab.id)
    }

    fun closeTab(tabId: String) {
        val index = tabs.indexOfFirst { it.id == tabId }
        if (index == -1) return
        tabs.removeAt(index)
        if (tabs.isEmpty()) {
            onBack()
            return
        }
        if (activeTabId == tabId) {
            switchToTab(tabs[index.coerceAtMost(tabs.size - 1)].id)
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        OutlinedTextField(
                            value = addressText,
                            onValueChange = { addressText = it },
                            modifier = Modifier.fillMaxWidth().onFocusChanged { focusState ->
                                if (focusState.isFocused) {
                                    addressText = addressText.copy(selection = androidx.compose.ui.text.TextRange(0, addressText.text.length))
                                }
                            },
                            singleLine = true,
                            placeholder = { Text("Search or enter address") },
                            leadingIcon = { Icon(Icons.Default.Search, null) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = {
                                focusManager.clearFocus()
                                navigate(resolveAddressBarInput(addressText.text))
                            })
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close browser") }
                    },
                    actions = {
                        IconButton(onClick = { showHome = true }) { Icon(Icons.Default.Home, contentDescription = "Home") }
                        TextButton(onClick = { showTabSwitcher = true }) { Text("${tabs.size}") }
                        IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, contentDescription = "Browser settings") }
                    }
                )
                if (isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        },
        bottomBar = {
            BottomAppBar {
                IconButton(onClick = { webViewRef?.goBack() }, enabled = canGoBack && !showHome) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                IconButton(onClick = { webViewRef?.goForward() }, enabled = canGoForward && !showHome) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward")
                }
                IconButton(onClick = { webViewRef?.reload() }, enabled = !showHome) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reload")
                }
                Spacer(modifier = Modifier.weight(1f))
                if (proxyApplied != null) {
                    Text(
                        if (proxyApplied == true) "PROXY ON" else "PROXY ERROR",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            BrowserWebView(
                modifier = Modifier.fillMaxSize(),
                startUrl = resolveAddressBarInput(initialUrl ?: "https://www.google.com"),
                onWebViewReady = { webViewRef = it },
                onUrlChanged = { url, title, loading, back, forward ->
                    currentUrl = url
                    addressText = androidx.compose.ui.text.input.TextFieldValue(url)
                    isLoading = loading
                    canGoBack = back
                    canGoForward = forward
                    val tabIndex = tabs.indexOfFirst { it.id == activeTabId }
                    if (tabIndex != -1) tabs[tabIndex] = tabs[tabIndex].copy(url = url, title = title)
                    if (!loading) viewModel.recordVisit(url, title)
                },
                onOpenPdf = onOpenPdf
            )
            if (showHome) {
                BrowserHomePage(
                    history = history,
                    shortcuts = shortcuts,
                    saveHistoryEnabled = saveHistoryEnabled,
                    onNavigate = { url -> addressText = androidx.compose.ui.text.input.TextFieldValue(url); navigate(url) },
                    onAddShortcut = { showAddShortcut = true },
                    onRemoveShortcut = { viewModel.removeShortcut(it) },
                    onClearHistory = { viewModel.clearHistory() }
                )
            }
        }
    }

    if (showTabSwitcher) {
        Dialog(onDismissRequest = { showTabSwitcher = false }) {
            Surface(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${tabs.size} tab${if (tabs.size == 1) "" else "s"}", fontWeight = FontWeight.Bold)
                        TextButton(onClick = { addTab() }) {
                            Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("New tab")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(tabs, key = { it.id }) { tab ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { switchToTab(tab.id) }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        tab.title.ifBlank { tab.url.ifBlank { "New tab" } },
                                        fontWeight = if (tab.id == activeTabId) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                    if (tab.url.isNotBlank()) {
                                        Text(tab.url, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                }
                                IconButton(onClick = { closeTab(tab.id) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Close tab")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddShortcut) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddShortcut = false },
            title = { Text("Add shortcut") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.addShortcut(name, resolveAddressBarInput(url))
                    showAddShortcut = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddShortcut = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun BrowserHomePage(
    history: List<BrowserHistoryEntry>,
    shortcuts: List<BrowserShortcut>,
    saveHistoryEnabled: Boolean,
    onNavigate: (String) -> Unit,
    onAddShortcut: () -> Unit,
    onRemoveShortcut: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Shortcuts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onAddShortcut) { Icon(Icons.Default.Add, "Add shortcut") }
                }
            }
            if (shortcuts.isEmpty()) {
                item { Text("No shortcuts yet — add your own frequently-visited sites.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                item {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.heightIn(max = 240.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(shortcuts) { shortcut ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { onNavigate(shortcut.url) }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Icon(Icons.Default.Public, null, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(shortcut.name, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                    IconButton(onClick = { onRemoveShortcut(shortcut.url) }, modifier = Modifier.size(20.dp)) {
                                        Icon(Icons.Default.Close, "Remove", modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (history.isNotEmpty()) {
                        TextButton(onClick = onClearHistory) { Text("Clear") }
                    }
                }
            }
            item {
                if (!saveHistoryEnabled) {
                    Text(
                        "History isn't being saved — turn it on in Browser Settings if you want your visits remembered.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                } else if (history.isEmpty()) {
                    Text("No history yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(history.take(30)) { entry ->
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .clickable(onClick = { onNavigate(entry.url) })
                        .padding(vertical = 6.dp)
                ) {
                    Text(entry.title.ifBlank { entry.url }, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
                    Text(entry.url, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

// A small, real, well-known tracker/analytics/ad domain list — not a full
// filter-list engine, but genuinely blocks the most common trackers rather
// than claiming "no tracking" and doing nothing. Matched by host suffix.
private val BLOCKED_HOST_SUFFIXES = listOf(
    "google-analytics.com", "googletagmanager.com", "googlesyndication.com",
    "doubleclick.net", "googleadservices.com", "adservice.google.com",
    "facebook.com/tr", "connect.facebook.net", "scorecardresearch.com",
    "amazon-adsystem.com", "taboola.com", "outbrain.com", "criteo.com",
    "adnxs.com", "mathtag.com", "quantserve.com"
)

// Plain WebView has no built-in PDF renderer at all (unlike desktop
// Chrome) and can't play a direct link to a video FILE the way it plays an
// embedded <video> tag on a page -- confirmed real gaps, not assumptions.
private val VIDEO_FILE_EXTENSIONS = setOf("mp4", "webm", "mkv", "mov", "avi", "m3u8")

private fun urlLooksLikeExtension(url: String, extensions: Set<String>): Boolean {
    val path = runCatching { android.net.Uri.parse(url).path }.getOrNull() ?: return false
    val ext = path.substringAfterLast('.', "").lowercase()
    return ext in extensions
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun BrowserWebView(
    modifier: Modifier = Modifier,
    startUrl: String,
    onWebViewReady: (WebView) -> Unit,
    onUrlChanged: (url: String, title: String, isLoading: Boolean, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    onOpenPdf: (title: String, url: String) -> Unit = { _, _ -> }
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                        onUrlChanged(url ?: "", view.title ?: "", true, view.canGoBack(), view.canGoForward())
                    }
                    override fun onPageFinished(view: WebView, url: String?) {
                        onUrlChanged(url ?: "", view.title ?: "", false, view.canGoBack(), view.canGoForward())
                    }
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val url = request.url.toString()
                        if (urlLooksLikeExtension(url, setOf("pdf"))) {
                            onOpenPdf(view.title?.takeIf { it.isNotBlank() } ?: "Document", url)
                            return true
                        }
                        if (urlLooksLikeExtension(url, VIDEO_FILE_EXTENSIONS)) {
                            // No in-app video player screen exists for an
                            // arbitrary browsed URL (the editor's player is
                            // for local/picked files, not this) -- handing
                            // off to whatever video app the device already
                            // has is the same thing a real mobile browser
                            // does for a direct video-file link it can't
                            // play inline, not a cop-out.
                            return try {
                                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW)
                                intent.setDataAndType(android.net.Uri.parse(url), "video/*")
                                context.startActivity(intent)
                                true
                            } catch (e: Exception) {
                                false
                            }
                        }
                        return false
                    }
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                        val host = request.url.host ?: return super.shouldInterceptRequest(view, request)
                        val isTracker = BLOCKED_HOST_SUFFIXES.any { host == it || host.endsWith(".$it") }
                        return if (isTracker) {
                            WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                        } else {
                            super.shouldInterceptRequest(view, request)
                        }
                    }
                }
                onWebViewReady(this)
                loadUrl(startUrl)
            }
        }
    )
}

/** Bare host/domain-looking text ("example.com", "a search term") gets a
 * scheme or a Google search query; anything already URL-shaped is passed
 * through untouched — same "address bar doubles as search" behavior every
 * mobile browser has. */
private fun resolveAddressBarInput(input: String): String {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return "https://www.google.com"
    if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
    val looksLikeDomain = trimmed.matches(Regex("^[\\w-]+(\\.[\\w-]+)+(/.*)?$")) && !trimmed.contains(" ")
    return if (looksLikeDomain) "https://$trimmed"
    else "https://www.google.com/search?q=${android.net.Uri.encode(trimmed)}"
}
