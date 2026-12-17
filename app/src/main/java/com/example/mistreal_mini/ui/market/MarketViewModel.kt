package com.example.mistreal_mini.ui.market

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mistreal_mini.data.Resource
import com.example.mistreal_mini.data.api.MarketQuote
import com.example.mistreal_mini.data.api.RemoteBusiness
import com.example.mistreal_mini.data.api.RemoteDiscoveryPoi
import com.example.mistreal_mini.data.repository.BusinessRepository
import com.example.mistreal_mini.data.repository.MarketRepository
import com.example.mistreal_mini.util.LocationHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Backs the Market screen: three ticker bands (crypto/forex/tickers) plus
 * category/search over businesses, native-first with an external fallback
 * when nothing native matches. Deliberately separate from BusinessViewModel
 * — that one already owns DiscoverySearchScreen's native-only search and
 * stays untouched; this one additionally surfaces the external half
 * businessRoutes.ts's /search only populates when native results are empty.
 */
@HiltViewModel
class MarketViewModel @Inject constructor(
    private val marketRepository: MarketRepository,
    private val businessRepository: BusinessRepository,
    private val locationHelper: LocationHelper
) : ViewModel() {

    private val _quotes = MutableStateFlow<List<MarketQuote>>(emptyList())
    val tickerBands: StateFlow<Map<String, List<MarketQuote>>> = _quotes
        .map { quotes -> quotes.filter { it.price != null }.groupBy { it.band ?: "tickers" } }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyMap())

    init {
        viewModelScope.launch {
            val result = marketRepository.getWatchlist()
            // No fake fallback — an empty/failed watchlist means an honest
            // empty state (see MarketScreen's "Market data unavailable"),
            // never a hardcoded quote list standing in for real prices.
            _quotes.value = (result as? Resource.Success)?.data?.filter { it.price != null } ?: emptyList()
        }
        loadFlashAdverts()
    }

    private val _selectedTicker = MutableStateFlow<String?>("BTC")
    val selectedTicker = _selectedTicker.asStateFlow()

    private val _selectedAssetClass = MutableStateFlow("crypto")
    val selectedAssetClass = _selectedAssetClass.asStateFlow()

    private val _chartTheme = MutableStateFlow("Cyber") // "Green/Red", "Cyber", "Neon"
    val chartTheme = _chartTheme.asStateFlow()

    private val _chartCandles = MutableStateFlow<List<com.example.mistreal_mini.data.api.MarketCandle>>(emptyList())
    val chartCandles = _chartCandles.asStateFlow()

    // Was always-visible as a single static inline card showing literal text
    // ("Live Candlestick Series (N points)") instead of an actual chart —
    // confirmed real rendering (wicks/bodies/MA) only ever existed in
    // Settings' MarketAlertsSection, completely disconnected from this
    // screen. Now a real popup, triggered per-ticker-tap like the user asked.
    private val _showChartDialog = MutableStateFlow(false)
    val showChartDialog: StateFlow<Boolean> = _showChartDialog.asStateFlow()

    private val _isLoadingChart = MutableStateFlow(false)
    val isLoadingChart: StateFlow<Boolean> = _isLoadingChart.asStateFlow()

    private val _showMovingAverage = MutableStateFlow(false)
    val showMovingAverage: StateFlow<Boolean> = _showMovingAverage.asStateFlow()

    // Triggered price alerts the user previously set (MarketAlertsSection in
    // Settings is where they're created) -- the data was already persisted
    // and queryable via the same getAlerts() SettingsViewModel uses, just
    // never surfaced as "history" anywhere outside Settings. Feeds the new
    // "Market Alerts" tab in RecordsScreen.
    private val _triggeredAlerts = MutableStateFlow<List<com.example.mistreal_mini.data.api.MarketAlert>>(emptyList())
    val triggeredAlerts: StateFlow<List<com.example.mistreal_mini.data.api.MarketAlert>> = _triggeredAlerts.asStateFlow()

    fun fetchTriggeredAlerts() {
        viewModelScope.launch {
            val result = marketRepository.getAlerts()
            _triggeredAlerts.value = (result as? Resource.Success)?.data
                ?.filter { it.triggeredAt != null }
                ?.sortedByDescending { it.triggeredAt }
                ?: emptyList()
        }
    }

    private val _showFibonacci = MutableStateFlow(false)
    val showFibonacci: StateFlow<Boolean> = _showFibonacci.asStateFlow()

    // RSI is computed client-side from the same candle series already
    // fetched for the price chart -- no new API call, same as the moving
    // average above.
    private val _showRsi = MutableStateFlow(false)
    val showRsi: StateFlow<Boolean> = _showRsi.asStateFlow()

    // null = showing the daily series (client-side sliced by timeframeDays);
    // non-null = a real intraday re-fetch shown as-is, same split as
    // MarketAlertsSection's existing chart dialog — there's no hourly
    // granularity to slice out of a daily series, so 1h/4h is a real second
    // network call, not a client-side zoom.
    private val _intradayInterval = MutableStateFlow<String?>(null)
    val intradayInterval: StateFlow<String?> = _intradayInterval.asStateFlow()

    private val _timeframeDays = MutableStateFlow(180)
    val timeframeDays: StateFlow<Int> = _timeframeDays.asStateFlow()

    // Ticker search — finds any symbol beyond the fixed three bands above,
    // quoted/charted on-demand via the existing selectTicker() path rather
    // than needing it pre-populated in a proactively-polled watchlist.
    private val _symbolSearchResults = MutableStateFlow<List<com.example.mistreal_mini.data.api.SymbolSearchResult>>(emptyList())
    val symbolSearchResults: StateFlow<List<com.example.mistreal_mini.data.api.SymbolSearchResult>> = _symbolSearchResults.asStateFlow()

    private val _isSearchingSymbols = MutableStateFlow(false)
    val isSearchingSymbols: StateFlow<Boolean> = _isSearchingSymbols.asStateFlow()

    private var searchJob: kotlinx.coroutines.Job? = null

    fun searchSymbols(query: String) {
        searchJob?.cancel()
        if (query.isBlank()) {
            _symbolSearchResults.value = emptyList()
            return
        }
        searchJob = viewModelScope.launch {
            kotlinx.coroutines.delay(300) // debounce — avoid a request per keystroke
            _isSearchingSymbols.value = true
            val result = marketRepository.searchSymbols(query)
            _symbolSearchResults.value = (result as? Resource.Success)?.data.orEmpty()
            _isSearchingSymbols.value = false
        }
    }

    fun clearSymbolSearch() {
        searchJob?.cancel()
        _symbolSearchResults.value = emptyList()
    }

    // Only ever non-null for a crypto symbol opened from a search result that
    // isn't in the server's hand-curated COINGECKO_ID_MAP — carried alongside
    // the selected ticker so the intraday re-fetch below also has it.
    private var selectedCoingeckoId: String? = null

    fun selectTicker(symbol: String, assetClass: String = "crypto", coingeckoId: String? = null) {
        _selectedTicker.value = symbol
        _selectedAssetClass.value = assetClass
        selectedCoingeckoId = coingeckoId
        _showChartDialog.value = true
        _intradayInterval.value = null
        _timeframeDays.value = 180
        _showMovingAverage.value = false
        _showFibonacci.value = false
        _showRsi.value = false
        viewModelScope.launch {
            _isLoadingChart.value = true
            val result = marketRepository.getCandles(symbol, assetClass, coingeckoId = coingeckoId)
            if (result is Resource.Success) {
                _chartCandles.value = result.data.orEmpty()
            }
            _isLoadingChart.value = false
        }
    }

    fun closeChartDialog() {
        _showChartDialog.value = false
    }

    fun toggleMovingAverage() {
        _showMovingAverage.value = !_showMovingAverage.value
    }

    fun toggleFibonacci() {
        _showFibonacci.value = !_showFibonacci.value
    }

    fun toggleRsi() {
        _showRsi.value = !_showRsi.value
    }

    fun selectTimeframeDays(days: Int) {
        _timeframeDays.value = days
        _intradayInterval.value = null
    }

    /** 1h/4h re-fetch a real intraday series — there's no hourly granularity inside the daily series to slice client-side. */
    fun selectIntradayInterval(interval: String) {
        val symbol = _selectedTicker.value ?: return
        val assetClass = _selectedAssetClass.value
        _intradayInterval.value = interval
        viewModelScope.launch {
            _isLoadingChart.value = true
            val result = marketRepository.getCandles(symbol, assetClass, interval, selectedCoingeckoId)
            if (result is Resource.Success) {
                _intradayCandles.value = result.data.orEmpty()
            }
            _isLoadingChart.value = false
        }
    }

    private val _intradayCandles = MutableStateFlow<List<com.example.mistreal_mini.data.api.MarketCandle>>(emptyList())
    val intradayCandles: StateFlow<List<com.example.mistreal_mini.data.api.MarketCandle>> = _intradayCandles.asStateFlow()

    fun setChartTheme(theme: String) {
        _chartTheme.value = theme
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow("All")
    val selectedCategory = _selectedCategory.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching = _isSearching.asStateFlow()

    // Fetched once and reused, same reasoning as BusinessViewModel's own
    // copy of this — a GPS fix is comparatively slow and the user's
    // position doesn't meaningfully change mid-search.
    private var cachedSearchLocation: android.location.Location? = null

    private val searchResult: StateFlow<Resource<com.example.mistreal_mini.data.repository.BusinessSearchResult>?> = _selectedCategory
        .combine(_searchQuery) { cat, query -> cat to query }
        .mapLatest { (cat, query) ->
            _isSearching.value = true
            if (cachedSearchLocation == null) {
                cachedSearchLocation = locationHelper.getCurrentLocation()
            }
            val loc = cachedSearchLocation
            val result = businessRepository.searchBusinessesRemoteFull(cat, query, loc?.latitude, loc?.longitude)
            _isSearching.value = false
            result
        }.stateIn(viewModelScope, SharingStarted.Lazily, null)

    val nativeResults: StateFlow<List<RemoteBusiness>> = searchResult
        .map { (it as? Resource.Success)?.data?.native ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // Only ever non-empty when nativeResults is empty — matches the
    // backend's own "fallback, not supplement" rule (businessRoutes.ts).
    val externalResults: StateFlow<List<RemoteDiscoveryPoi>> = searchResult
        .map { (it as? Resource.Success)?.data?.external ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun onCategorySelected(category: String) {
        _selectedCategory.value = category
    }

    // --- Marketplace (classifieds advert feed) — business-only posting,
    // kept as a separate toggle alongside the existing business-search
    // section rather than replacing it, so today's search behavior is
    // completely unchanged when this toggle is off (the default).
    private val _marketplaceMode = MutableStateFlow(false)
    val marketplaceMode = _marketplaceMode.asStateFlow()

    fun setMarketplaceMode(enabled: Boolean) {
        _marketplaceMode.value = enabled
    }

    val myBusiness: StateFlow<com.example.mistreal_mini.data.local.entity.BusinessEntity?> =
        businessRepository.getMyBusiness().stateIn(viewModelScope, SharingStarted.Lazily, null)

    private val _advertCategory = MutableStateFlow("All")
    val advertCategory = _advertCategory.asStateFlow()

    private val _isLoadingAdverts = MutableStateFlow(false)
    val isLoadingAdverts = _isLoadingAdverts.asStateFlow()

    private val _adverts = MutableStateFlow<List<com.example.mistreal_mini.data.api.RemoteAdvert>>(emptyList())
    val adverts = _adverts.asStateFlow()

    private val _isPostingAdvert = MutableStateFlow(false)
    val isPostingAdvert = _isPostingAdvert.asStateFlow()

    private val _advertPostError = MutableStateFlow<String?>(null)
    val advertPostError = _advertPostError.asStateFlow()

    // Holiday flash placement — separate surface from _adverts above, never
    // mixed into the normal listing. Visibility is server-computed from
    // each advert's location, so this is just "whatever's eligible right
    // now," refreshed whenever the Market screen loads.
    private val _flashAdverts = MutableStateFlow<List<com.example.mistreal_mini.data.api.FlashAdvert>>(emptyList())
    val flashAdverts = _flashAdverts.asStateFlow()

    fun loadFlashAdverts() {
        viewModelScope.launch {
            val result = businessRepository.getFlashAdverts()
            _flashAdverts.value = (result as? Resource.Success)?.data ?: emptyList()
        }
    }

    fun onAdvertCategorySelected(category: String) {
        _advertCategory.value = category
        loadAdverts()
    }

    fun loadAdverts() {
        viewModelScope.launch {
            _isLoadingAdverts.value = true
            val result = businessRepository.getAdverts(_advertCategory.value)
            _adverts.value = (result as? Resource.Success)?.data ?: emptyList()
            _isLoadingAdverts.value = false
        }
    }

    fun postAdvert(
        businessId: String, title: String, description: String?, price: String?, originalPrice: String?,
        category: String, imageUri: android.net.Uri?, context: android.content.Context, onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _isPostingAdvert.value = true
            _advertPostError.value = null
            val result = businessRepository.createAdvert(businessId, title, description, price, originalPrice, category, imageUri, context)
            _isPostingAdvert.value = false
            if (result is Resource.Success) {
                loadAdverts()
                onResult(true)
            } else {
                _advertPostError.value = (result as? Resource.Error)?.message ?: "Failed to post advert"
                onResult(false)
            }
        }
    }
}
