package com.example.mistreal_mini.ui.market

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.mistreal_mini.data.api.MarketQuote
import com.example.mistreal_mini.data.api.RemoteBusiness
import com.example.mistreal_mini.data.api.RemoteDiscoveryPoi
import com.example.mistreal_mini.ui.business.BusinessCategories
import com.example.mistreal_mini.ui.dashboard.components.ads.AdHostViewModel
import com.example.mistreal_mini.ui.dashboard.components.ads.AdMediaView

/**
 * Ticker bands + an ad slot + category/search over businesses, native-first
 * with an external (non-Mistreal, no contact promise) fallback when a
 * search matches nothing native. Every piece here reuses an existing
 * pipeline (MarketRepository's watchlist, AdHostViewModel/AdMediaView,
 * BusinessCategories, BusinessResultCard) rather than introducing a second
 * version of any of them — see MarketViewModel for what's actually new.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketScreen(
    onBack: () -> Unit,
    onContactBusiness: (RemoteBusiness) -> Unit,
    onViewBusinessDetail: (RemoteBusiness) -> Unit,
    // Confirmed gap: this screen previously had no profile button at all.
    onMyProfileClick: () -> Unit = {},
    // Market had no way to reach saved chart analyses / triggered price
    // alerts, even though both were already persisted -- RecordsScreen
    // (Routes.ARCHIVE) already shows this for Intelligence, just needed an
    // entry point here too (see its new "Market Alerts" tab).
    onOpenHistory: () -> Unit = {},
    // An advert's card always deep-links to the POSTING business's owner
    // profile — never a personal profile — matching the original vision
    // exactly and reusing the same Routes.ownerProfile(...) builder
    // BusinessDetailScreen's own onViewOwnerProfile already uses.
    onViewOwnerProfile: (ownerDeviceId: String, ownerName: String?, ownerPhotoUrl: String?, businessId: String) -> Unit = { _, _, _, _ -> },
    // Moved here from Dashboard's own bottomBar — this 5-button row now lives
    // on each of its 5 destination screens instead, so jumping between them
    // doesn't require detouring back through Dashboard every time.
    onOpenGames: () -> Unit = {},
    onOpenReels: () -> Unit = {},
    onOpenWatchHub: () -> Unit = {},
    onOpenChat: () -> Unit = {},
    // A business's own "website" link should open the same in-app browser
    // every other content link in this app uses -- was a raw ACTION_VIEW
    // hand-off to an external browser, the one inconsistency found when
    // auditing every link-opening call site in the app.
    onOpenBrowser: (String) -> Unit = {},
    // Shared instance with the rest of the app (see MainActivity) — lets a
    // ticker's chart dialog open the same AI drafting popup the Intelligence
    // feed's "AI Analysis" buttons already use, with zero separate AI wiring.
    chatViewModel: com.example.mistreal_mini.ui.chat.ChatViewModel? = null,
    viewModel: MarketViewModel = hiltViewModel(),
    adHostViewModel: AdHostViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var aiAnalysisContext by remember { mutableStateOf<String?>(null) }
    val tickerBands by viewModel.tickerBands.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val nativeResults by viewModel.nativeResults.collectAsState()
    val externalResults by viewModel.externalResults.collectAsState()
    val dueAd by adHostViewModel.dueAd.collectAsState()
    val marketplaceMode by viewModel.marketplaceMode.collectAsState()
    val myBusiness by viewModel.myBusiness.collectAsState()
    val advertCategory by viewModel.advertCategory.collectAsState()
    val isLoadingAdverts by viewModel.isLoadingAdverts.collectAsState()
    val adverts by viewModel.adverts.collectAsState()
    var showPostAdvertDialog by remember { mutableStateOf(false) }

    LaunchedEffect(marketplaceMode) {
        if (marketplaceMode) viewModel.loadAdverts()
    }

    val selectedTicker by viewModel.selectedTicker.collectAsState()
    val chartCandles by viewModel.chartCandles.collectAsState()
    val chartTheme by viewModel.chartTheme.collectAsState()
    val showChartDialog by viewModel.showChartDialog.collectAsState()
    val isLoadingChart by viewModel.isLoadingChart.collectAsState()
    val showMovingAverage by viewModel.showMovingAverage.collectAsState()
    val showFibonacci by viewModel.showFibonacci.collectAsState()
    val showRsi by viewModel.showRsi.collectAsState()
    val intradayInterval by viewModel.intradayInterval.collectAsState()
    val intradayCandles by viewModel.intradayCandles.collectAsState()
    val timeframeDays by viewModel.timeframeDays.collectAsState()
    val selectedAssetClass by viewModel.selectedAssetClass.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Market Hub") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") } },
                actions = {
                    IconButton(onClick = onOpenHistory) {
                        Icon(Icons.Default.History, contentDescription = "History")
                    }
                    IconButton(onClick = onMyProfileClick) {
                        Icon(Icons.Default.Person, contentDescription = "My Profile")
                    }
                }
            )
        },
        bottomBar = {
            com.example.mistreal_mini.ui.chat.components.InstagramStyleBottomBar(
                selectedTab = 1,
                onTabSelected = { tab ->
                    when (tab) {
                        0 -> onOpenGames()
                        2 -> onOpenReels()
                        3 -> onOpenWatchHub()
                        4 -> onOpenChat()
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize()) {
            // --- Holiday flash placement (paid, location-aware — see
            // GET /api/adverts/flash) — deliberately above the ticker bands,
            // and never mixed into the Businesses/Marketplace tabs below.
            item {
                val flashAdverts by viewModel.flashAdverts.collectAsState()
                FlashAdBar(
                    adverts = flashAdverts,
                    onSelect = { ad -> ad.ownerDeviceId?.let { onViewOwnerProfile(it, ad.ownerName, null, ad.businessId) } }
                )
            }

            // --- Ticker bands: three glass ribbons, staggered into a
            // staircase and scrolling in alternating directions so they
            // read as one continuous rolling motif, not three identical
            // rows. Tapping any chip opens the real chart popup below.
            // Honest empty state if the backend returned nothing at all —
            // no fallback fake prices (there used to be a hardcoded 30-quote
            // list standing in here; TickerRibbon's own empty guard already
            // renders nothing per-row, this just covers the "all three are
            // empty" case with an explicit message instead of silence).
            if (tickerBands.isEmpty()) {
                item {
                    Text(
                        "Market data unavailable.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.Gray,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
            item { TickerRibbon(label = "CRYPTO", quotes = tickerBands["crypto"].orEmpty(), step = 0, onSelect = { viewModel.selectTicker(it.symbol, it.assetClass ?: "crypto") }) }
            item { TickerRibbon(label = "FOREX", quotes = tickerBands["forex"].orEmpty(), step = 1, onSelect = { viewModel.selectTicker(it.symbol, it.assetClass ?: "forex") }) }
            item { TickerRibbon(label = "TICKERS & COMMODITIES", quotes = tickerBands["tickers"].orEmpty(), step = 2, onSelect = { viewModel.selectTicker(it.symbol, it.assetClass ?: "commodity") }) }

            // --- Ticker search — finds any symbol beyond the three fixed
            // bands above, quoted/charted on-demand (see MarketViewModel.
            // searchSymbols' comment) rather than needing it pre-populated
            // in a proactively-polled watchlist.
            item {
                var tickerSearchQuery by remember { mutableStateOf("") }
                val searchResults by viewModel.symbolSearchResults.collectAsState()
                val isSearching by viewModel.isSearchingSymbols.collectAsState()

                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    OutlinedTextField(
                        value = tickerSearchQuery,
                        onValueChange = { tickerSearchQuery = it; viewModel.searchSymbols(it) },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search any ticker (stocks, crypto)...") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = {
                            if (tickerSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { tickerSearchQuery = ""; viewModel.clearSymbolSearch() }) {
                                    Icon(Icons.Default.ArrowBack, contentDescription = "Clear")
                                }
                            }
                        },
                        singleLine = true
                    )
                    if (isSearching) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                    }
                    searchResults.forEach { result ->
                        ListItem(
                            headlineContent = { Text(result.symbol, fontWeight = FontWeight.Bold) },
                            supportingContent = { Text(result.name, maxLines = 1) },
                            trailingContent = { Text(result.assetClass.uppercase(), style = MaterialTheme.typography.labelSmall, color = Color.Gray) },
                            modifier = Modifier.clickable {
                                viewModel.selectTicker(result.symbol, result.assetClass, result.coingeckoId)
                                tickerSearchQuery = ""
                                viewModel.clearSymbolSearch()
                            }
                        )
                    }
                }
            }

            // --- Ad slot ---
            dueAd?.let { ad ->
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .clickable { adHostViewModel.trackEngagedClick(ad.id) }
                    ) {
                        AdMediaView(ad = ad, modifier = Modifier.fillMaxSize())
                        Text(
                            ad.caption ?: "Sponsored",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .background(Color.Black.copy(alpha = 0.5f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // --- Businesses / Marketplace segmented toggle — defaults to
            // Businesses (today's unchanged search behavior); Marketplace is
            // the new classifieds advert feed.
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !marketplaceMode,
                        onClick = { viewModel.setMarketplaceMode(false) },
                        label = { Text("Businesses") }
                    )
                    FilterChip(
                        selected = marketplaceMode,
                        onClick = { viewModel.setMarketplaceMode(true) },
                        label = { Text("Marketplace") }
                    )
                }
            }

            if (!marketplaceMode) {
                // --- Search ---
                item {
                    Column(modifier = Modifier.padding(16.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { viewModel.onSearchQueryChanged(it) },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Search goods, services, or a business...") },
                            leadingIcon = { Icon(Icons.Default.Search, null) },
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() })
                        )
                    }
                }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(listOf("All") + BusinessCategories) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { viewModel.onCategorySelected(cat) },
                                label = { Text(cat) }
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(12.dp)) }

                if (isSearching && nativeResults.isEmpty() && externalResults.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                } else if (nativeResults.isNotEmpty()) {
                    items(nativeResults.chunked(2)) { rowBusinesses ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowBusinesses.forEach { business ->
                                Box(modifier = Modifier.weight(1f)) {
                                    BusinessGridCard(
                                        business,
                                        onContact = { onContactBusiness(business) },
                                        onClick = { onViewBusinessDetail(business) }
                                    )
                                }
                            }
                            if (rowBusinesses.size < 2) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                } else if (externalResults.isNotEmpty()) {
                    item {
                        Text(
                            "No matching businesses on Mistreal yet — here's what's nearby outside the app. We can't vouch for these.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    items(externalResults) { poi ->
                        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            ExternalResultCard(poi, onOpenBrowser)
                        }
                    }
                } else {
                    item {
                        Text(
                            "No results yet — try a different category or search term.",
                            color = Color.Gray,
                            modifier = Modifier.padding(32.dp)
                        )
                    }
                }
            } else {
                // --- Marketplace: classifieds advert feed (business-only posting) ---
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Marketplace", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (myBusiness != null) {
                            Button(onClick = { showPostAdvertDialog = true }) { Text("Post New Advert") }
                        }
                    }
                }
                if (myBusiness == null) {
                    item {
                        Text(
                            "Register a business in Business Hub to post an advert here.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(listOf("All") + BusinessCategories) { cat ->
                            FilterChip(
                                selected = advertCategory == cat,
                                onClick = { viewModel.onAdvertCategorySelected(cat) },
                                label = { Text(cat) }
                            )
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(12.dp)) }
                if (isLoadingAdverts && adverts.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                } else if (adverts.isEmpty()) {
                    item {
                        Text(
                            "No adverts yet — try a different category, or be the first to post one.",
                            color = Color.Gray,
                            modifier = Modifier.padding(32.dp)
                        )
                    }
                } else {
                    items(adverts.chunked(2)) { rowAdverts ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowAdverts.forEach { advert ->
                                Box(modifier = Modifier.weight(1f)) {
                                    AdvertCard(
                                        advert = advert,
                                        onClick = {
                                            advert.ownerDeviceId?.let { ownerDeviceId ->
                                                onViewOwnerProfile(ownerDeviceId, advert.ownerName, advert.ownerPhotoUrl, advert.businessId)
                                            }
                                        }
                                    )
                                }
                            }
                            if (rowAdverts.size < 2) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (showChartDialog) {
        TickerChartDialog(
            symbol = selectedTicker ?: "",
            assetClass = selectedAssetClass,
            dailyCandles = chartCandles,
            intradayCandles = intradayCandles,
            intradayInterval = intradayInterval,
            timeframeDays = timeframeDays,
            isLoading = isLoadingChart,
            showMovingAverage = showMovingAverage,
            showFibonacci = showFibonacci,
            showRsi = showRsi,
            chartTheme = chartTheme,
            onThemeChange = { viewModel.setChartTheme(it) },
            onToggleMovingAverage = { viewModel.toggleMovingAverage() },
            onToggleFibonacci = { viewModel.toggleFibonacci() },
            onToggleRsi = { viewModel.toggleRsi() },
            onSelectTimeframe = { viewModel.selectTimeframeDays(it) },
            onSelectIntraday = { viewModel.selectIntradayInterval(it) },
            onDismiss = { viewModel.closeChartDialog() },
            onAiAnalysisClick = if (chatViewModel != null) {
                {
                    val series = if (intradayInterval != null) intradayCandles else chartCandles.takeLast(timeframeDays)
                    val summary = summarizeCandlesForPrompt(selectedTicker ?: "", series)
                    aiAnalysisContext = "MARKET_ANALYSIS: Provide a concise technical analysis of ${selectedTicker} ($selectedAssetClass). $summary Cover trend, momentum, and key support/resistance levels. This is not financial advice."
                }
            } else null
        )
    }

    if (aiAnalysisContext != null && chatViewModel != null) {
        com.example.mistreal_mini.ui.util.AiInsightPopup(
            contextText = aiAnalysisContext!!,
            onClose = { aiAnalysisContext = null },
            viewModel = chatViewModel
        )
    }

    if (showPostAdvertDialog) {
        myBusiness?.let { business ->
            PostAdvertDialog(
                isPosting = viewModel.isPostingAdvert.collectAsState().value,
                error = viewModel.advertPostError.collectAsState().value,
                onDismiss = { showPostAdvertDialog = false },
                onPost = { title, description, price, originalPrice, category, imageUri ->
                    viewModel.postAdvert(business.businessId, title, description, price, originalPrice, category, imageUri, context) { success ->
                        if (success) showPostAdvertDialog = false
                    }
                }
            )
        }
    }
}

/**
 * Image-forward grid card (image on top, details below) replacing the old
 * thumbnail+row layout — meant to sit two-up in a chunked grid, same visual
 * language as a typical e-commerce product tile. Price/discount only render
 * from real seller-entered data (RemoteAdvert.price/originalPrice); there is
 * no fabricated rating or markdown anywhere in this card.
 */
@Composable
private fun AdvertCard(advert: com.example.mistreal_mini.data.api.RemoteAdvert, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column {
            Box {
                if (!advert.imageUrl.isNullOrBlank()) {
                    coil.compose.AsyncImage(
                        model = advert.imageUrl,
                        contentDescription = advert.title,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Language, null, tint = Color.Gray, modifier = Modifier.size(32.dp))
                    }
                }
                discountPercent(advert.price, advert.originalPrice)?.let { pct ->
                    Surface(
                        shape = RoundedCornerShape(bottomEnd = 8.dp),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.TopStart)
                    ) {
                        Text(
                            "-$pct%", color = Color.White, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Column(modifier = Modifier.padding(8.dp)) {
                Text(advert.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                Spacer(modifier = Modifier.height(2.dp))
                advert.price?.let {
                    Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                }
                if (!advert.originalPrice.isNullOrBlank() && advert.originalPrice != advert.price) {
                    Text(
                        advert.originalPrice,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.Gray,
                        textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(advert.category, style = MaterialTheme.typography.labelSmall, color = Color.Gray, maxLines = 1)
                Text("by ${advert.ownerName ?: "Unknown"}", style = MaterialTheme.typography.labelSmall, color = Color.Gray, maxLines = 1)
            }
        }
    }
}

/**
 * Only ever returns a value when BOTH prices are real and parse to actual
 * numbers with originalPrice genuinely higher — otherwise null, so the badge
 * never shows a fabricated or nonsensical percentage. Strips everything but
 * digits/decimal point since price is free-text ("₦1,200", "$9.99", "40").
 */
private fun discountPercent(price: String?, originalPrice: String?): Int? {
    val current = price?.filter { it.isDigit() || it == '.' }?.toDoubleOrNull() ?: return null
    val original = originalPrice?.filter { it.isDigit() || it == '.' }?.toDoubleOrNull() ?: return null
    if (original <= current || original <= 0.0) return null
    return (((original - current) / original) * 100).toInt().coerceIn(1, 99)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostAdvertDialog(
    isPosting: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onPost: (title: String, description: String?, price: String?, originalPrice: String?, category: String, imageUri: android.net.Uri?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var originalPrice by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(BusinessCategories.first()) }
    var imageUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val imagePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri -> imageUri = uri }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Post New Advert") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text("Price") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = originalPrice,
                    onValueChange = { originalPrice = it },
                    label = { Text("Original price (optional — shows as a discount)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BusinessCategories) { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                    }
                }
                TextButton(onClick = { imagePicker.launch("image/*") }) {
                    Text(if (imageUri == null) "Add Photo" else "Photo selected")
                }
                if (error != null) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank() && !isPosting,
                onClick = {
                    onPost(title, description.ifBlank { null }, price.ifBlank { null }, originalPrice.ifBlank { null }, category, imageUri)
                }
            ) {
                if (isPosting) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                else Text("Post")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/**
 * Feeds a ticker's own recent price action into the "AI Analysis" prompt
 * instead of asking the model to analyze a symbol it has no actual data
 * for. Deliberately simple arithmetic (not a second API call) — period
 * change and range — since the model itself does the real interpretation.
 */
private fun summarizeCandlesForPrompt(symbol: String, candles: List<com.example.mistreal_mini.data.api.MarketCandle>): String {
    if (candles.isEmpty()) return "No recent price data is available for $symbol."
    val first = candles.first()
    val last = candles.last()
    val periodChangePercent = if (first.close != 0.0) ((last.close - first.close) / first.close) * 100 else 0.0
    val high = candles.maxOf { it.high }
    val low = candles.minOf { it.low }
    return "Over the last ${candles.size} periods: opened near ${first.close}, now at ${last.close} " +
        "(${"%.2f".format(periodChangePercent)}% change), ranging between $low and $high."
}

/**
 * Replaces what used to be an always-visible inline card that never actually
 * drew a chart — just literal text claiming one existed ("Live Candlestick
 * Series (N points)"). This is a real popup, triggered per-ticker-tap, built
 * on the genuine Canvas-drawn chart (wicks/bodies/MA/trend-line) that
 * previously only existed inside Settings' Market Alerts section, completely
 * unreachable from this screen. Adds Fibonacci retracement on top of that
 * existing chart (new) and the same 1M/3M/6M + real-intraday-refetch
 * timeframe split Settings' dialog already uses, so both chart surfaces in
 * this app now behave identically instead of one being real and one fake.
 */
@Composable
private fun TickerChartDialog(
    symbol: String,
    assetClass: String,
    dailyCandles: List<com.example.mistreal_mini.data.api.MarketCandle>,
    intradayCandles: List<com.example.mistreal_mini.data.api.MarketCandle>,
    intradayInterval: String?,
    timeframeDays: Int,
    isLoading: Boolean,
    showMovingAverage: Boolean,
    showFibonacci: Boolean,
    showRsi: Boolean,
    chartTheme: String,
    onThemeChange: (String) -> Unit,
    onToggleMovingAverage: () -> Unit,
    onToggleFibonacci: () -> Unit,
    onToggleRsi: () -> Unit,
    onSelectTimeframe: (Int) -> Unit,
    onSelectIntraday: (String) -> Unit,
    onDismiss: () -> Unit,
    onAiAnalysisClick: (() -> Unit)? = null
) {
    // CoinGecko's free /ohlc tier has no hourly granularity to request —
    // confirmed in marketDataService.ts, not assumed — so intraday chips are
    // only offered for non-crypto, same gate Settings' dialog already uses.
    val supportsIntraday = assetClass != "crypto"
    val displayedCandles = if (intradayInterval != null) intradayCandles else dailyCandles.takeLast(timeframeDays)

    // Was fillMaxWidth().padding(16.dp) with a fixed 200dp chart box inside —
    // candles never used more than a small fraction of the screen no matter
    // the device. Now genuinely full-screen: the chart itself gets whatever
    // vertical space is left via weight(1f) below, instead of a hardcoded height.
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        com.example.mistreal_mini.ui.components.GlassPanel(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(0.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp).fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        com.example.mistreal_mini.ui.components.ThinkingTreeIcon(size = 20.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(symbol, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        onAiAnalysisClick?.let { onClick ->
                            IconButton(onClick = onClick) {
                                Icon(Icons.Default.Psychology, "AI Analysis", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.ArrowBack, contentDescription = "Close") }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("Cyber", "Neon", "Classic").forEach { theme ->
                        FilterChip(
                            selected = chartTheme == theme,
                            onClick = { onThemeChange(theme) },
                            label = { Text(theme, fontSize = 10.sp) },
                            modifier = Modifier.height(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            when (chartTheme) {
                                "Neon" -> Color(0xFF0F172A)
                                "Cyber" -> Color(0xFF0D0221)
                                else -> Color.Black.copy(alpha = 0.8f)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isLoading && displayedCandles.isEmpty()) {
                        CircularProgressIndicator(color = Color.White)
                    } else {
                        com.example.mistreal_mini.ui.settings.CandlestickChart(
                            candles = displayedCandles,
                            modifier = Modifier.fillMaxSize(),
                            showMovingAverage = showMovingAverage,
                            showFibonacci = showFibonacci
                        )
                    }
                }

                if (showRsi && displayedCandles.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    com.example.mistreal_mini.ui.settings.RsiPanel(
                        candles = displayedCandles,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.3f))
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = showMovingAverage, onClick = onToggleMovingAverage, label = { Text("MA 20", fontSize = 10.sp) })
                    FilterChip(selected = showFibonacci, onClick = onToggleFibonacci, label = { Text("Fibonacci", fontSize = 10.sp) })
                    FilterChip(selected = showRsi, onClick = onToggleRsi, label = { Text("RSI", fontSize = 10.sp) })
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("1M" to 30, "3M" to 90, "6M" to 180).forEach { (label, days) ->
                        FilterChip(
                            selected = intradayInterval == null && timeframeDays == days,
                            onClick = { onSelectTimeframe(days) },
                            label = { Text(label, fontSize = 10.sp) }
                        )
                    }
                    if (supportsIntraday) {
                        listOf("1h", "4h").forEach { interval ->
                            FilterChip(
                                selected = intradayInterval == interval,
                                onClick = { onSelectIntraday(interval) },
                                label = { Text(interval, fontSize = 10.sp) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Same looped-list auto-scroll idea as the ticker ribbons below, different
 * content —
 * kept as its own composable rather than generified over both, since a
 * flash-ad card (image/title/price/owner) and a ticker chip (symbol/price/
 * change%) don't share enough shape to be worth forcing into one type.
 */
@Composable
private fun FlashAdBar(adverts: List<com.example.mistreal_mini.data.api.FlashAdvert>, onSelect: (com.example.mistreal_mini.data.api.FlashAdvert) -> Unit) {
    if (adverts.isEmpty()) return
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val endlessAdverts = remember(adverts) { adverts + adverts + adverts }

    LaunchedEffect(adverts) {
        while (true) {
            kotlinx.coroutines.delay(2500)
            val currentIdx = listState.firstVisibleItemIndex
            val targetIdx = (currentIdx + 1) % endlessAdverts.size
            listState.animateScrollToItem(targetIdx)
        }
    }

    Column(modifier = Modifier.padding(top = 8.dp)) {
        Text("🎉 HOLIDAY FLASH SALES", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp))
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(endlessAdverts) { ad -> FlashAdChip(ad, onClick = { onSelect(ad) }) }
        }
    }
}

@Composable
private fun FlashAdChip(ad: com.example.mistreal_mini.data.api.FlashAdvert, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
        modifier = Modifier.clickable { onClick() }
    ) {
        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (ad.imageUrl != null) {
                coil.compose.AsyncImage(
                    model = ad.imageUrl,
                    contentDescription = ad.title,
                    modifier = Modifier.size(32.dp).clip(RoundedCornerShape(6.dp)),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Column {
                Text(ad.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                ad.price?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
            }
        }
    }
}

/**
 * Three ticker bands rendered as glass "ribbons," not plain labeled lists:
 * a pill-shaped frosted strip per asset class, each staggered a step
 * further right than the last (a staircase layout via `step`) and scrolling
 * in alternating directions so the three together read as one continuous
 * rolling motif instead of three identical rows doing the same thing.
 *
 * Scroll is continuous frame-by-frame `scrollBy`, not the old
 * jump-to-next-item `animateScrollToItem` every 2.2s -- that visibly
 * snapped on every tick; this actually rolls. The looped list is scrolled
 * to its middle copy on first composition so motion can run in either
 * direction without ever touching index 0, and is snapped back by exactly
 * one copy's width whenever it drifts into the first or last copy --
 * invisible since every copy is identical.
 */
@Composable
private fun TickerRibbon(label: String, quotes: List<MarketQuote>, step: Int, onSelect: (MarketQuote) -> Unit) {
    if (quotes.isEmpty()) return
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val loopedQuotes = remember(quotes) { quotes + quotes + quotes }
    val direction = if (step % 2 == 0) 1f else -1f
    val backgroundColor = MaterialTheme.colorScheme.background

    LaunchedEffect(quotes) {
        listState.scrollToItem(quotes.size)
        var lastFrameNanos = 0L
        while (true) {
            val frameNanos = withFrameNanos { it }
            if (lastFrameNanos != 0L) {
                val deltaSeconds = (frameNanos - lastFrameNanos) / 1_000_000_000f
                listState.scrollBy(34f * direction * deltaSeconds)
                val index = listState.firstVisibleItemIndex
                if (index >= quotes.size * 2) {
                    listState.scrollToItem(index - quotes.size, listState.firstVisibleItemScrollOffset)
                } else if (index < quotes.size / 2) {
                    listState.scrollToItem(index + quotes.size, listState.firstVisibleItemScrollOffset)
                }
            }
            lastFrameNanos = frameNanos
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (16 + step * 18).dp, end = (16 + (2 - step) * 10).dp, top = 10.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.Gray)
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.03f))
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
        ) {
            LazyRow(
                state = listState,
                userScrollEnabled = false,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(loopedQuotes) { quote -> TickerChip(quote, onClick = { onSelect(quote) }) }
            }
            // Fades chips at each edge into the ribbon's own background
            // instead of cutting them off sharply, so they look like
            // they're rolling in/out rather than clipped. A fixed height
            // (not fillMaxHeight) because this Box sits inside a
            // LazyColumn item, which measures with an unbounded max
            // height -- fillMaxHeight against an unbounded constraint
            // throws at runtime. Any mismatch against the ribbon's real
            // height is invisible anyway since the outer Box clips to
            // its own pill shape.
            Box(
                modifier = Modifier
                    .height(80.dp)
                    .width(28.dp)
                    .align(Alignment.CenterStart)
                    .background(Brush.horizontalGradient(listOf(backgroundColor, Color.Transparent)))
            )
            Box(
                modifier = Modifier
                    .height(80.dp)
                    .width(28.dp)
                    .align(Alignment.CenterEnd)
                    .background(Brush.horizontalGradient(listOf(Color.Transparent, backgroundColor)))
            )
        }
    }
}

@Composable
private fun TickerChip(quote: MarketQuote, onClick: () -> Unit) {
    val isUp = (quote.changePercent ?: 0.0) >= 0.0
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text(quote.symbol, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
            Text(
                quote.price?.let { "%.2f".format(it) } ?: "—",
                style = MaterialTheme.typography.bodySmall
            )
            quote.changePercent?.let {
                Text(
                    "%+.2f%%".format(it),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUp) Color(0xFF4CAF50) else Color.Red
                )
            }
        }
    }
}

/**
 * Business-grid counterpart to AdvertCard — same image-on-top tile shape,
 * but a business isn't a priced product, so the bottom block shows what's
 * actually real instead: category and confirmedMeetupsCount (an existing
 * field, not a fabricated star rating — see RemoteBusiness, no rating field
 * exists anywhere in this model).
 */
@Composable
private fun BusinessGridCard(business: RemoteBusiness, onContact: () -> Unit, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column {
            if (!business.logoUrl.isNullOrBlank()) {
                coil.compose.AsyncImage(
                    model = business.logoUrl,
                    contentDescription = business.name,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Person, null, tint = Color.Gray, modifier = Modifier.size(32.dp))
                }
            }
            Column(modifier = Modifier.padding(8.dp)) {
                Text(business.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                Spacer(modifier = Modifier.height(2.dp))
                Text(business.category, style = MaterialTheme.typography.labelSmall, color = Color.Gray, maxLines = 1)
                if (business.confirmedMeetupsCount > 0) {
                    Text(
                        "${business.confirmedMeetupsCount} confirmed meetups",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onContact,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Icon(Icons.Default.Call, null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Contact", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun ExternalResultCard(poi: RemoteDiscoveryPoi, onOpenBrowser: (String) -> Unit) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(poi.name, fontWeight = FontWeight.Bold)
            Text(poi.address, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            Text("Found outside Mistreal", style = MaterialTheme.typography.labelSmall, color = Color.Gray)

            val phone = poi.contactPhone
            val website = poi.website
            if (phone != null || website != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row {
                    if (phone != null) {
                        OutlinedButton(onClick = {
                            context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:$phone")))
                        }) {
                            Icon(Icons.Default.Call, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Call")
                        }
                    }
                    if (website != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(onClick = { onOpenBrowser(website) }) {
                            Icon(Icons.Default.Language, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Website")
                        }
                    }
                }
            }
        }
    }
}
