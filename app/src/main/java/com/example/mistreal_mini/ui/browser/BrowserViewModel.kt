package com.example.mistreal_mini.ui.browser

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.example.mistreal_mini.data.local.PreferenceManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject

data class BrowserHistoryEntry(val url: String, val title: String, val timestamp: Long)
data class BrowserShortcut(val name: String, val url: String)

private const val MAX_HISTORY_ENTRIES = 200

@HiltViewModel
class BrowserViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferenceManager: PreferenceManager
) : ViewModel() {

    // null = not yet attempted, true = applied (or deliberately "none"),
    // false = a proxy was configured but the device's WebView doesn't
    // support PROXY_OVERRIDE (older WebView build) — surfaced in the UI
    // rather than silently browsing unproxied when the user expects otherwise.
    private val _proxyApplied = MutableStateFlow<Boolean?>(null)
    val proxyApplied: StateFlow<Boolean?> = _proxyApplied.asStateFlow()

    fun applyProxyFromSettings() {
        viewModelScope.launch {
            val type = preferenceManager.browserProxyType.first()
            if (type == "none") {
                clearProxy()
                _proxyApplied.value = true
                return@launch
            }
            val host = preferenceManager.browserProxyHost.first()
            val port = preferenceManager.browserProxyPort.first()
            if (host.isBlank()) {
                _proxyApplied.value = true
                return@launch
            }
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                _proxyApplied.value = false
                return@launch
            }
            val scheme = if (type == "socks5") "socks5" else "http"
            val config = ProxyConfig.Builder()
                .addProxyRule("$scheme://$host:$port")
                .build()
            // setProxyOverride(config, executor, listener) — executor runs
            // the completion Runnable synchronously (no background thread
            // needed for this), listener is a no-op "done" callback.
            ProxyController.getInstance().setProxyOverride(config, { command -> command.run() }, {})
            _proxyApplied.value = true
        }
    }

    private fun clearProxy() {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            ProxyController.getInstance().clearProxyOverride({ command -> command.run() }, {})
        }
    }

    val saveHistoryEnabled: StateFlow<Boolean> = run {
        val flow = MutableStateFlow(false)
        viewModelScope.launch { preferenceManager.browserSaveHistory.collect { flow.value = it } }
        flow.asStateFlow()
    }

    private val _history = MutableStateFlow<List<BrowserHistoryEntry>>(emptyList())
    val history: StateFlow<List<BrowserHistoryEntry>> = _history.asStateFlow()

    private val _shortcuts = MutableStateFlow<List<BrowserShortcut>>(emptyList())
    val shortcuts: StateFlow<List<BrowserShortcut>> = _shortcuts.asStateFlow()

    init {
        viewModelScope.launch {
            _history.value = parseHistory(preferenceManager.browserHistoryJson.first())
            _shortcuts.value = parseShortcuts(preferenceManager.browserShortcutsJson.first())
        }
    }

    /** No-op when the user hasn't opted into saving history — checked here, not just at the call site, so every entry point stays honest about the setting. */
    fun recordVisit(url: String, title: String) {
        if (url.isBlank() || !url.startsWith("http")) return
        viewModelScope.launch {
            if (!preferenceManager.browserSaveHistory.first()) return@launch
            val updated = (listOf(BrowserHistoryEntry(url, title, System.currentTimeMillis())) + _history.value)
                .distinctBy { it.url }
                .take(MAX_HISTORY_ENTRIES)
            _history.value = updated
            preferenceManager.setBrowserHistoryJson(serializeHistory(updated))
        }
    }

    fun clearHistory() {
        _history.value = emptyList()
        viewModelScope.launch { preferenceManager.setBrowserHistoryJson("[]") }
    }

    fun addShortcut(name: String, url: String) {
        if (name.isBlank() || url.isBlank()) return
        val updated = _shortcuts.value + BrowserShortcut(name, url)
        _shortcuts.value = updated
        viewModelScope.launch { preferenceManager.setBrowserShortcutsJson(serializeShortcuts(updated)) }
    }

    fun removeShortcut(url: String) {
        val updated = _shortcuts.value.filterNot { it.url == url }
        _shortcuts.value = updated
        viewModelScope.launch { preferenceManager.setBrowserShortcutsJson(serializeShortcuts(updated)) }
    }

    private fun parseHistory(json: String): List<BrowserHistoryEntry> = try {
        val arr = JSONArray(json)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            BrowserHistoryEntry(o.getString("url"), o.optString("title", o.getString("url")), o.getLong("timestamp"))
        }
    } catch (e: Exception) { emptyList() }

    private fun serializeHistory(entries: List<BrowserHistoryEntry>): String {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(JSONObject().apply { put("url", e.url); put("title", e.title); put("timestamp", e.timestamp) })
        }
        return arr.toString()
    }

    private fun parseShortcuts(json: String): List<BrowserShortcut> = try {
        val arr = JSONArray(json)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            BrowserShortcut(o.getString("name"), o.getString("url"))
        }
    } catch (e: Exception) { emptyList() }

    private fun serializeShortcuts(entries: List<BrowserShortcut>): String {
        val arr = JSONArray()
        entries.forEach { e -> arr.put(JSONObject().apply { put("name", e.name); put("url", e.url) }) }
        return arr.toString()
    }
}
