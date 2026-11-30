package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.webkit.ValueCallback
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SettingsRepository
import com.example.model.BookmarkItem
import com.example.model.BrowserSettings
import com.example.model.BrowserTab
import com.example.model.ContextMenuTarget
import com.example.model.HistoryEntry
import com.example.model.JsDialogRequest
import com.example.model.MemorySnapshot
import com.example.model.PrivacyStats
import com.example.model.ProxyConfig
import com.example.model.ProxyStatus
import com.example.model.SavedCredential
import com.example.model.SearchEngine
import com.example.model.SshConfig
import com.example.model.TunnelMode
import com.example.privacy.BlockCategory
import com.example.proxy.Socks5ProxyBridge
import com.example.webview.WebViewPoolManager
import com.example.webview.autofillCredentialsInWebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.URLEncoder

data class BrowserUiState(
    val tabs: List<BrowserTab> = listOf(BrowserTab()),
    val activeTabId: String = tabs.first().id,
    val settings: BrowserSettings = BrowserSettings(),
    val bookmarks: List<BookmarkItem> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val credentials: List<SavedCredential> = emptyList(),
    val sessionStats: PrivacyStats = PrivacyStats(),
    val proxyStatus: ProxyStatus = ProxyStatus.Direct,
    val isTestingProxy: Boolean = false,
    val isOmniboxOpen: Boolean = false,
    val isTabStripExpanded: Boolean = false,
    val isBarMinimized: Boolean = false,
    val isDashboardOpen: Boolean = false,
    val dashboardTabIndex: Int = 0,
    val isMenuSheetOpen: Boolean = false,
    val isFindInPageOpen: Boolean = false,
    val findQuery: String = "",
    val navigationToken: Long = 0L,
    val memorySnapshot: MemorySnapshot = MemorySnapshot(),
    val pendingJsDialog: JsDialogRequest? = null,
    val contextMenuTarget: ContextMenuTarget? = null,
    val statusToast: String? = null
) {
    val activeTab: BrowserTab
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
}

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    val poolManager = WebViewPoolManager()
    private val proxyBridge = Socks5ProxyBridge()

    private val _uiState = MutableStateFlow(BrowserUiState())
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null
    private var lastRecordedHistoryUrl: String = ""
    private val failedTabIds = mutableSetOf<String>()
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var connectivityManager: ConnectivityManager? = null

    init {
        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { settings ->
                val prevProxy = _uiState.value.settings.proxyConfig
                val prevSsh = _uiState.value.settings.sshConfig
                _uiState.update { it.copy(settings = settings) }
                if (prevProxy != settings.proxyConfig || prevSsh != settings.sshConfig) {
                    proxyBridge.applyConfiguration(settings.proxyConfig, settings.sshConfig)
                }
            }
        }
        viewModelScope.launch {
            settingsRepo.bookmarksFlow.collect { bookmarks ->
                _uiState.update { it.copy(bookmarks = bookmarks) }
            }
        }
        viewModelScope.launch {
            settingsRepo.historyFlow.collect { history ->
                _uiState.update { it.copy(history = history) }
            }
        }
        viewModelScope.launch {
            settingsRepo.credentialsFlow.collect { creds ->
                _uiState.update { it.copy(credentials = creds) }
            }
        }
        viewModelScope.launch {
            proxyBridge.status.collect { status ->
                _uiState.update { it.copy(proxyStatus = status) }
            }
        }
        viewModelScope.launch {
            proxyBridge.tunnelRecovered.collect {
                val active = _uiState.value.activeTab
                if (!active.isHome && failedTabIds.remove(active.id)) {
                    poolManager.get(active.id)?.reload()
                    _uiState.update { it.copy(statusToast = "Tunnel reconnected — reloading page") }
                }
            }
        }
        registerNetworkCallback(application)
        proxyBridge.applyConfiguration(_uiState.value.settings.proxyConfig, _uiState.value.settings.sshConfig)
        refreshMemorySnapshot()
    }

    private fun registerNetworkCallback(app: Application) {
        runCatching {
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    proxyBridge.onNetworkAvailable()
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    if (networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                        proxyBridge.onNetworkAvailable()
                    }
                }
            }
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
            connectivityManager = cm
            networkCallback = callback
        }
    }

    fun navigateToInput(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return

        val resolvedUrl = resolveUserInputToUrl(trimmed, _uiState.value.settings)
        val activeId = _uiState.value.activeTabId
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == activeId) {
                        tab.copy(
                            url = resolvedUrl,
                            title = if (tab.title == "New Tab") extractDomainLabel(resolvedUrl) else tab.title,
                            isLoading = true,
                            progress = 10,
                            isHibernated = false,
                            savedWebState = null
                        )
                    } else tab
                },
                isOmniboxOpen = false,
                isTabStripExpanded = false,
                isBarMinimized = false,
                isDashboardOpen = false,
                navigationToken = state.navigationToken + 1
            )
        }
        refreshMemorySnapshot()
    }

    fun openNewTab(initialUrl: String = "") {
        val newTab = BrowserTab(
            url = initialUrl,
            title = if (initialUrl.isBlank()) "New Tab" else extractDomainLabel(initialUrl)
        )
        val currentActiveId = _uiState.value.activeTabId
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs + newTab,
                activeTabId = newTab.id,
                isTabStripExpanded = false,
                isOmniboxOpen = initialUrl.isBlank(),
                isBarMinimized = false,
                navigationToken = state.navigationToken + 1
            )
        }
        hibernateBackgroundTabsIfNeeded(newTab.id, currentActiveId)
    }

    /**
     * Opens a link in a background hibernated tab without leaving the current page or consuming WebView RAM.
     */
    fun openBackgroundTab(url: String) {
        val bgTab = BrowserTab(
            url = url,
            title = extractDomainLabel(url),
            isHibernated = true
        )
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs + bgTab,
                statusToast = "Opened in background tab"
            )
        }
        refreshMemorySnapshot()
    }

    fun selectTab(tabId: String) {
        if (tabId == _uiState.value.activeTabId) return
        val prevActiveId = _uiState.value.activeTabId
        _uiState.update { state ->
            state.copy(
                activeTabId = tabId,
                tabs = state.tabs.map { tab ->
                    if (tab.id == tabId) tab.copy(isHibernated = false, lastActiveAt = System.currentTimeMillis())
                    else tab
                },
                isBarMinimized = false
            )
        }
        hibernateBackgroundTabsIfNeeded(tabId, prevActiveId)
    }

    fun cycleTab(delta: Int) {
        val tabs = _uiState.value.tabs
        if (tabs.size <= 1) return
        val currentIdx = tabs.indexOfFirst { it.id == _uiState.value.activeTabId }.coerceAtLeast(0)
        val nextIdx = (currentIdx + delta).mod(tabs.size)
        selectTab(tabs[nextIdx].id)
    }

    fun closeTab(tabId: String) {
        poolManager.destroyTab(tabId)
        _uiState.update { state ->
            val remaining = state.tabs.filterNot { it.id == tabId }
            if (remaining.isEmpty()) {
                val fresh = BrowserTab()
                state.copy(
                    tabs = listOf(fresh),
                    activeTabId = fresh.id,
                    isTabStripExpanded = false
                )
            } else {
                val newActive = if (state.activeTabId == tabId) remaining.last().id else state.activeTabId
                state.copy(tabs = remaining, activeTabId = newActive)
            }
        }
        refreshMemorySnapshot()
    }

    private fun hibernateBackgroundTabsIfNeeded(newActiveId: String, previousActiveId: String) {
        if (!_uiState.value.settings.autoHibernateTabs) {
            refreshMemorySnapshot()
            return
        }
        val savedStates = poolManager.hibernateInactiveTabs(activeTabId = newActiveId, maxActiveWebViews = 1)
        if (savedStates.isNotEmpty() || previousActiveId != newActiveId) {
            _uiState.update { state ->
                state.copy(
                    tabs = state.tabs.map { tab ->
                        if (tab.id in savedStates) {
                            tab.copy(
                                isHibernated = true,
                                savedWebState = savedStates[tab.id] ?: tab.savedWebState,
                                isLoading = false
                            )
                        } else tab
                    }
                )
            }
        }
        refreshMemorySnapshot()
    }

    fun goBack(): Boolean {
        val activeId = _uiState.value.activeTabId
        val webView = poolManager.get(activeId)
        if (webView != null && webView.canGoBack()) {
            webView.goBack()
            return true
        }
        return false
    }

    fun goForward() {
        val webView = poolManager.get(_uiState.value.activeTabId)
        if (webView != null && webView.canGoForward()) {
            webView.goForward()
        }
    }

    fun reloadOrStop() {
        val active = _uiState.value.activeTab
        val webView = poolManager.get(active.id) ?: return
        if (active.isLoading) {
            webView.stopLoading()
            onProgressChanged(active.id, 100, false)
        } else {
            webView.reload()
        }
    }

    fun toggleDesktopMode() {
        val active = _uiState.value.activeTab
        val nextDesktop = !active.isDesktopMode
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map {
                    if (it.id == active.id) it.copy(isDesktopMode = nextDesktop) else it
                },
                isMenuSheetOpen = false
            )
        }
        poolManager.get(active.id)?.let { webView ->
            webView.settings.userAgentString = if (nextDesktop) {
                "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            } else {
                null
            }
            webView.reload()
        }
    }

    fun onTitleChanged(tabId: String, title: String) {
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { if (it.id == tabId) it.copy(title = title) else it }
            )
        }
    }

    fun onUrlChanged(tabId: String, url: String, canGoBack: Boolean, canGoForward: Boolean) {
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map {
                    if (it.id == tabId) {
                        it.copy(url = url, canGoBack = canGoBack, canGoForward = canGoForward)
                    } else it
                }
            )
        }
    }

    fun onPageVisited(tabId: String, url: String, title: String) {
        if (!_uiState.value.settings.saveHistoryEnabled) return
        if (!url.startsWith("http", ignoreCase = true)) return
        if (url == lastRecordedHistoryUrl) return
        lastRecordedHistoryUrl = url

        val entry = HistoryEntry(
            title = title.ifBlank { extractDomainLabel(url) },
            url = url
        )
        val updated = listOf(entry) + _uiState.value.history.filterNot { it.url == url }.take(499)
        viewModelScope.launch {
            settingsRepo.saveHistory(updated)
        }
    }

    fun onProgressChanged(tabId: String, progress: Int, isLoading: Boolean) {
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map {
                    if (it.id == tabId) it.copy(progress = progress, isLoading = isLoading) else it
                }
            )
        }
    }

    fun onBlockedResource(tabId: String, category: BlockCategory) {
        _uiState.update { state ->
            val addAd = if (category == BlockCategory.AD) 1 else 0
            val addTracker = if (category == BlockCategory.TRACKER) 1 else 0
            state.copy(
                sessionStats = state.sessionStats.copy(
                    adsBlocked = state.sessionStats.adsBlocked + addAd,
                    trackersBlocked = state.sessionStats.trackersBlocked + addTracker
                ),
                tabs = state.tabs.map { tab ->
                    if (tab.id == tabId) {
                        tab.copy(
                            tabStats = tab.tabStats.copy(
                                adsBlocked = tab.tabStats.adsBlocked + addAd,
                                trackersBlocked = tab.tabStats.trackersBlocked + addTracker
                            )
                        )
                    } else tab
                }
            )
        }
    }

    fun onTrackingParamsStripped(tabId: String, count: Int) {
        if (count <= 0) return
        _uiState.update { state ->
            state.copy(
                sessionStats = state.sessionStats.copy(
                    trackingParamsStripped = state.sessionStats.trackingParamsStripped + count
                ),
                tabs = state.tabs.map { tab ->
                    if (tab.id == tabId) {
                        tab.copy(
                            tabStats = tab.tabStats.copy(
                                trackingParamsStripped = tab.tabStats.trackingParamsStripped + count
                            )
                        )
                    } else tab
                }
            )
        }
    }

    fun onRendererCrashed(tabId: String) {
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map {
                    if (it.id == tabId) it.copy(isHibernated = true, isLoading = false) else it
                },
                statusToast = "Renderer memory recovered"
            )
        }
        refreshMemorySnapshot()
    }

    fun setBarMinimized(minimized: Boolean) {
        if (_uiState.value.isBarMinimized != minimized) {
            _uiState.update { it.copy(isBarMinimized = minimized) }
        }
    }

    fun setOmniboxOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isOmniboxOpen = open,
                isTabStripExpanded = false,
                isBarMinimized = false
            )
        }
    }

    fun toggleTabStripExpanded() {
        _uiState.update {
            it.copy(
                isTabStripExpanded = !it.isTabStripExpanded,
                isBarMinimized = false
            )
        }
    }

    fun setDashboardOpen(open: Boolean, initialTab: Int = _uiState.value.dashboardTabIndex) {
        if (open) refreshMemorySnapshot()
        _uiState.update {
            it.copy(
                isDashboardOpen = open,
                dashboardTabIndex = initialTab,
                isMenuSheetOpen = false
            )
        }
    }

    fun setDashboardTabIndex(index: Int) {
        _uiState.update { it.copy(dashboardTabIndex = index) }
    }

    fun setMenuSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isMenuSheetOpen = open, isDashboardOpen = false) }
    }

    fun setFindInPageOpen(open: Boolean) {
        if (!open) {
            poolManager.get(_uiState.value.activeTabId)?.clearMatches()
        }
        _uiState.update {
            it.copy(
                isFindInPageOpen = open,
                isMenuSheetOpen = false,
                findQuery = if (open) it.findQuery else ""
            )
        }
    }

    fun updateFindQuery(query: String) {
        _uiState.update { it.copy(findQuery = query) }
        val webView = poolManager.get(_uiState.value.activeTabId) ?: return
        if (query.isBlank()) {
            webView.clearMatches()
        } else {
            webView.findAllAsync(query)
        }
    }

    fun findNext(forward: Boolean) {
        poolManager.get(_uiState.value.activeTabId)?.findNext(forward)
    }

    fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
        viewModelScope.launch {
            settingsRepo.updateSettings(transform)
        }
    }

    fun applyProxyConfig(config: ProxyConfig) {
        viewModelScope.launch {
            settingsRepo.updateSettings { it.copy(proxyConfig = config) }
            proxyBridge.applyConfiguration(config, _uiState.value.settings.sshConfig)
            if (config.tunnelMode == TunnelMode.SOCKS5) {
                testSocks5Proxy(config)
            }
        }
    }

    fun connectSshTunnel(sshConfig: SshConfig) {
        val sshProxyConfig = _uiState.value.settings.proxyConfig.copy(tunnelMode = TunnelMode.SSH_PROXY)
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingProxy = true) }
            settingsRepo.updateSettings {
                it.copy(proxyConfig = sshProxyConfig, sshConfig = sshConfig)
            }
            proxyBridge.connectSshTunnel(sshConfig, sshProxyConfig)
            _uiState.update { it.copy(isTestingProxy = false) }
        }
    }

    fun disableProxyTemporarily() {
        val disabled = _uiState.value.settings.proxyConfig.copy(tunnelMode = TunnelMode.DIRECT)
        applyProxyConfig(disabled)
        val active = _uiState.value.activeTab
        if (!active.isHome) {
            poolManager.get(active.id)?.reload()
        }
    }

    fun reconnectTunnelAndReload() {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingProxy = true) }
            val ok = proxyBridge.reconnectNow()
            _uiState.update { it.copy(isTestingProxy = false) }
            val active = _uiState.value.activeTab
            if (ok && !active.isHome) {
                failedTabIds.remove(active.id)
                poolManager.get(active.id)?.reload()
                _uiState.update { it.copy(statusToast = "Reconnected — reloading page") }
            } else if (!ok) {
                _uiState.update { it.copy(statusToast = "Tunnel still unreachable") }
            }
        }
    }

    fun onMainFrameError(tabId: String, errorCode: Int) {
        failedTabIds.add(tabId)
        if (_uiState.value.settings.proxyConfig.tunnelMode != TunnelMode.DIRECT) {
            viewModelScope.launch {
                proxyBridge.reconnectNow()
            }
        }
    }

    fun onMainFrameSuccess(tabId: String) {
        failedTabIds.remove(tabId)
    }

    fun testSocks5Proxy(config: ProxyConfig = _uiState.value.settings.proxyConfig) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingProxy = true) }
            val result = proxyBridge.testConnection(config)
            _uiState.update { it.copy(proxyStatus = result, isTestingProxy = false) }
        }
    }

    fun toggleBookmarkForActiveTab() {
        val active = _uiState.value.activeTab
        if (active.url.isBlank()) return
        val current = _uiState.value.bookmarks
        val exists = current.any { it.url == active.url }
        val next = if (exists) {
            current.filterNot { it.url == active.url }
        } else {
            current + BookmarkItem(
                title = active.title.ifBlank { extractDomainLabel(active.url) },
                url = active.url
            )
        }
        viewModelScope.launch { settingsRepo.saveBookmarks(next) }
        _uiState.update {
            it.copy(
                isMenuSheetOpen = false,
                statusToast = if (exists) "Removed from bookmarks" else "Added to bookmarks"
            )
        }
    }

    fun removeBookmark(id: String) {
        val next = _uiState.value.bookmarks.filterNot { it.id == id }
        viewModelScope.launch { settingsRepo.saveBookmarks(next) }
    }

    fun deleteHistoryItem(id: String) {
        val next = _uiState.value.history.filterNot { it.id == id }
        viewModelScope.launch { settingsRepo.saveHistory(next) }
    }

    fun clearHistory() {
        lastRecordedHistoryUrl = ""
        viewModelScope.launch { settingsRepo.clearHistory() }
        _uiState.update { it.copy(statusToast = "History cleared") }
    }

    fun saveCredential(domain: String, username: String, password: String) {
        val cleanDomain = domain.trim().removePrefix("https://").removePrefix("http://")
            .substringBefore("/").lowercase()
        if (cleanDomain.isBlank() || username.isBlank() || password.isBlank()) return
        val current = _uiState.value.credentials
        val existingIdx = current.indexOfFirst { it.domain == cleanDomain && it.username == username.trim() }
        val item = SavedCredential(
            id = if (existingIdx >= 0) current[existingIdx].id else java.util.UUID.randomUUID().toString(),
            domain = cleanDomain,
            username = username.trim(),
            password = password
        )
        val next = if (existingIdx >= 0) {
            current.toMutableList().apply { set(existingIdx, item) }
        } else {
            listOf(item) + current
        }
        viewModelScope.launch { settingsRepo.saveCredentials(next) }
        _uiState.update { it.copy(statusToast = "Credential saved to encrypted vault") }
    }

    fun deleteCredential(id: String) {
        val next = _uiState.value.credentials.filterNot { it.id == id }
        viewModelScope.launch { settingsRepo.saveCredentials(next) }
    }

    fun autofillActiveTab(credential: SavedCredential) {
        val webView = poolManager.get(_uiState.value.activeTabId) ?: return
        autofillCredentialsInWebView(webView, credential.username, credential.password)
        _uiState.update {
            it.copy(
                isDashboardOpen = false,
                statusToast = "Autofilled ${credential.username}"
            )
        }
    }

    fun setSearchEngine(engine: SearchEngine) {
        updateSettings { it.copy(searchEngine = engine) }
    }

    fun trimMemoryNow() {
        val activeId = _uiState.value.activeTabId
        val saved = poolManager.hibernateInactiveTabs(activeTabId = activeId, maxActiveWebViews = 1)
        poolManager.trimMemoryAndCaches(clearDiskCache = true)
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id in saved) tab.copy(isHibernated = true, savedWebState = saved[tab.id])
                    else tab
                },
                statusToast = "RAM and caches trimmed"
            )
        }
        refreshMemorySnapshot()
    }

    fun panicWipeAllData() {
        viewModelScope.launch(Dispatchers.Main) {
            poolManager.wipeAllBrowsingData(getApplication())
            settingsRepo.clearHistory()
            lastRecordedHistoryUrl = ""
            val fresh = BrowserTab()
            _uiState.update { state ->
                state.copy(
                    tabs = listOf(fresh),
                    activeTabId = fresh.id,
                    sessionStats = PrivacyStats(),
                    isDashboardOpen = false,
                    isMenuSheetOpen = false,
                    statusToast = "All cookies, cache, history, and tabs wiped"
                )
            }
            refreshMemorySnapshot()
        }
    }

    fun refreshMemorySnapshot() {
        val hibernatedCount = _uiState.value.tabs.count {
            it.isHibernated || (it.id != _uiState.value.activeTabId && !it.isHome && poolManager.get(it.id) == null)
        }
        _uiState.update {
            it.copy(memorySnapshot = poolManager.memorySnapshot(hibernatedCount))
        }
    }

    fun showContextMenu(target: ContextMenuTarget) {
        _uiState.update { it.copy(contextMenuTarget = target) }
    }

    fun dismissContextMenu() {
        _uiState.update { it.copy(contextMenuTarget = null) }
    }

    fun showJsDialog(request: JsDialogRequest) {
        _uiState.update { it.copy(pendingJsDialog = request) }
    }

    fun clearJsDialog() {
        _uiState.update { it.copy(pendingJsDialog = null) }
    }

    fun clearStatusToast() {
        _uiState.update { it.copy(statusToast = null) }
    }

    fun registerFileChooserCallback(callback: ValueCallback<Array<Uri>>) {
        pendingFileCallback?.onReceiveValue(null)
        pendingFileCallback = callback
    }

    fun deliverFileChooserResult(uris: List<Uri>) {
        pendingFileCallback?.onReceiveValue(uris.toTypedArray())
        pendingFileCallback = null
    }

    override fun onCleared() {
        super.onCleared()
        networkCallback?.let { cb ->
            runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
        }
        networkCallback = null
        poolManager.destroyAll()
        proxyBridge.shutdown()
    }

    companion object {
        fun resolveUserInputToUrl(input: String, settings: BrowserSettings): String {
            val trimmed = input.trim()
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                return if (settings.httpsUpgradeEnabled && trimmed.startsWith("http://", ignoreCase = true)) {
                    val host = trimmed.removePrefix("http://").substringBefore("/").substringBefore(":").lowercase()
                    if (host == "localhost" || host.startsWith("127.") || host.startsWith("192.168.")) {
                        trimmed
                    } else {
                        "https://" + trimmed.removePrefix("http://")
                    }
                } else {
                    trimmed
                }
            }
            val looksLikeDomain = !trimmed.contains(" ") &&
                trimmed.contains(".") &&
                !trimmed.startsWith(".") &&
                !trimmed.endsWith(".")
            return if (looksLikeDomain) {
                val scheme = if (settings.httpsUpgradeEnabled) "https://" else "http://"
                "$scheme$trimmed"
            } else {
                val encoded = URLEncoder.encode(trimmed, "UTF-8")
                settings.searchEngine.searchUrlTemplate.replace("%s", encoded)
            }
        }

        fun extractDomainLabel(url: String): String {
            return runCatching {
                Uri.parse(url).host?.removePrefix("www.") ?: url
            }.getOrDefault(url)
        }
    }
}
