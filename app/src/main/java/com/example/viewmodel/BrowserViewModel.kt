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
import com.example.download.BrowserDownloadManager
import com.example.home.DeviceTelemetryReader
import com.example.home.HomeWidgetDataManager
import com.example.home.MarketChartSnapshot
import com.example.home.SystemTelemetrySnapshot
import com.example.home.WeatherSnapshot
import com.example.model.BookmarkItem
import com.example.model.BrowserExtension
import com.example.model.BrowserSettings
import com.example.model.BrowserTab
import com.example.model.ClosedTabEntry
import com.example.model.ContextMenuTarget
import com.example.model.ControlDestination
import com.example.model.DownloadItem
import com.example.model.HistoryEntry
import com.example.model.HomeFavoriteSite
import com.example.model.HomeWidgetItem
import com.example.model.HomeWidgetType
import com.example.model.JsDialogRequest
import com.example.model.MemorySnapshot
import com.example.model.PendingDownloadPrompt
import com.example.model.PendingExternalAppIntent
import com.example.model.PendingSafeBrowsingAlert
import com.example.model.PendingSitePermissionRequest
import com.example.model.PersistedTabEntry
import com.example.model.PrivacyStats
import com.example.model.ProxyConfig
import com.example.model.ProxyStatus
import com.example.model.ReaderArticle
import com.example.model.SavedCredential
import com.example.model.SavedTabSession
import com.example.model.SearchEngine
import com.example.model.SitePermissionEntry
import com.example.model.SitePermissionType
import com.example.model.SshConfig
import com.example.model.TunnelMode
import com.example.model.WebViewEngineInfo
import com.example.privacy.AdBlockerEngine
import com.example.privacy.BlockCategory
import com.example.privacy.FilterListUpdater
import com.example.proxy.Socks5ProxyBridge
import com.example.proxy.V2RayUriParser
import com.example.pwa.PwaShortcutHelper
import com.example.webview.WebViewPoolManager
import com.example.webview.autofillCredentialsInWebView
import com.example.webview.extractReaderArticle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.math.abs

data class BrowserUiState(
    val tabs: List<BrowserTab> = listOf(BrowserTab()),
    val activeTabId: String = tabs.first().id,
    val closedTabs: List<ClosedTabEntry> = emptyList(),
    val settings: BrowserSettings = BrowserSettings(),
    val bookmarks: List<BookmarkItem> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val credentials: List<SavedCredential> = emptyList(),
    val sitePermissions: List<SitePermissionEntry> = emptyList(),
    val downloads: List<DownloadItem> = emptyList(),
    val extensions: List<BrowserExtension> = emptyList(),
    val homeFavorites: List<HomeFavoriteSite> = emptyList(),
    val homeWidgets: List<HomeWidgetItem> = emptyList(),
    val telemetry: SystemTelemetrySnapshot = SystemTelemetrySnapshot(),
    val weatherCache: WeatherSnapshot? = null,
    val marketCaches: Map<String, MarketChartSnapshot> = emptyMap(),
    val isSyncingWidget: Boolean = false,
    val isDownloadingWallpaper: Boolean = false,
    val sessionStats: PrivacyStats = PrivacyStats(),
    val proxyStatus: ProxyStatus = ProxyStatus.Direct,
    val isTestingProxy: Boolean = false,
    val isOmniboxOpen: Boolean = false,
    val isTabStripExpanded: Boolean = false,
    val isBarMinimized: Boolean = false,
    val isDashboardOpen: Boolean = false,
    val dashboardDestination: ControlDestination = ControlDestination.SETTINGS_HOME,
    val isMenuSheetOpen: Boolean = false,
    val isFindInPageOpen: Boolean = false,
    val isPwaStandaloneMode: Boolean = false,
    val pwaAppTitle: String = "",
    val findQuery: String = "",
    val navigationToken: Long = 0L,
    val memorySnapshot: MemorySnapshot = MemorySnapshot(),
    val webViewEngineInfo: WebViewEngineInfo = WebViewEngineInfo(),
    val readerArticle: ReaderArticle? = null,
    val pendingJsDialog: JsDialogRequest? = null,
    val pendingSafeBrowsingAlert: PendingSafeBrowsingAlert? = null,
    val pendingSitePermission: PendingSitePermissionRequest? = null,
    val pendingExternalIntent: PendingExternalAppIntent? = null,
    val pendingDownloadPrompt: PendingDownloadPrompt? = null,
    val contextMenuTarget: ContextMenuTarget? = null,
    val statusToast: String? = null,
    val filterRulesCount: Int = AdBlockerEngine.totalRuleCount(),
    val isUpdatingFilters: Boolean = false
) {
    val activeTab: BrowserTab
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
}

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    val poolManager = WebViewPoolManager()
    private val proxyBridge = Socks5ProxyBridge()
    val downloadManager = BrowserDownloadManager(application) { proxyBridge.activeLocalHttpPort }

    private val _uiState = MutableStateFlow(BrowserUiState())
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null
    private var lastRecordedHistoryUrl: String = ""
    private val failedTabIds = mutableSetOf<String>()
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var connectivityManager: ConnectivityManager? = null
    @Volatile
    private var isSessionRestored: Boolean = false

    init {
        poolManager.warmUpAsync(application)
        _uiState.update {
            it.copy(
                webViewEngineInfo = poolManager.getEngineInfo(application),
                telemetry = DeviceTelemetryReader.read(application)
            )
        }

        viewModelScope.launch {
            val initialSettings = settingsRepo.settingsFlow.first()
            val savedSession = settingsRepo.readInitialTabSession()
            if (initialSettings.restoreTabsOnLaunch && savedSession.tabs.isNotEmpty()) {
                val restoredTabs = savedSession.tabs.map { entry ->
                    BrowserTab(
                        id = entry.id.ifBlank { java.util.UUID.randomUUID().toString() },
                        title = entry.title.ifBlank {
                            if (entry.url.isBlank()) "New Tab" else extractDomainLabel(entry.url)
                        },
                        url = entry.url,
                        isDesktopMode = entry.isDesktopMode,
                        isPwaStandalone = entry.isPwaStandalone,
                        lastActiveAt = entry.lastActiveAt
                    )
                }
                val currentIntentTabs = _uiState.value.tabs.filter { !it.isHome }
                if (currentIntentTabs.isEmpty()) {
                    val targetActive = restoredTabs.firstOrNull { it.id == savedSession.activeTabId }?.id
                        ?: restoredTabs.last().id
                    _uiState.update { state ->
                        state.copy(
                            tabs = restoredTabs,
                            activeTabId = targetActive,
                            navigationToken = state.navigationToken + 1
                        )
                    }
                } else {
                    val merged = restoredTabs + currentIntentTabs
                    _uiState.update { state ->
                        state.copy(tabs = merged)
                    }
                }
            }
            isSessionRestored = true
        }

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
            settingsRepo.sitePermissionsFlow.collect { perms ->
                _uiState.update { it.copy(sitePermissions = perms) }
            }
        }
        viewModelScope.launch {
            settingsRepo.extensionsFlow.collect { exts ->
                _uiState.update { it.copy(extensions = exts) }
            }
        }
        viewModelScope.launch {
            settingsRepo.homeFavoritesFlow.collect { favs ->
                _uiState.update { it.copy(homeFavorites = favs) }
            }
        }
        viewModelScope.launch {
            settingsRepo.homeWidgetsFlow.collect { widgets ->
                _uiState.update { it.copy(homeWidgets = widgets) }
            }
        }
        viewModelScope.launch {
            downloadManager.downloads.collect { list ->
                _uiState.update { it.copy(downloads = list) }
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
        viewModelScope.launch(Dispatchers.IO) {
            val count = FilterListUpdater.loadCachedFilters(application)
            val cachedWeather = HomeWidgetDataManager.loadCachedWeather(application)
            val cachedMarkets = HomeWidgetDataManager.loadAllCachedMarkets(application)
            _uiState.update {
                it.copy(
                    filterRulesCount = count,
                    weatherCache = cachedWeather,
                    marketCaches = cachedMarkets
                )
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(2500L)
                val snap = _uiState.value
                if (snap.activeTab.isHome && !snap.isDashboardOpen) {
                    val hw = DeviceTelemetryReader.read(getApplication())
                    _uiState.update { it.copy(telemetry = hw) }
                }
            }
        }
    }

    fun updateAdBlockFilters() {
        if (_uiState.value.isUpdatingFilters) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingFilters = true) }
            val result = FilterListUpdater.syncFilterLists(getApplication()) {
                proxyBridge.activeLocalHttpPort
            }
            result.onSuccess { count ->
                _uiState.update {
                    it.copy(
                        isUpdatingFilters = false,
                        filterRulesCount = count,
                        statusToast = "Updated $count ad & tracker rules"
                    )
                }
                val active = _uiState.value.activeTab
                if (!active.isHome) {
                    poolManager.get(active.id)?.reload()
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isUpdatingFilters = false,
                        statusToast = "Could not download filter lists — check connection"
                    )
                }
            }
        }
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
                            title = if (tab.title == "New Tab" || tab.title == "Private Tab") {
                                extractDomainLabel(resolvedUrl)
                            } else tab.title,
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
                readerArticle = null,
                navigationToken = state.navigationToken + 1
            )
        }
        refreshMemorySnapshot()
        persistOpenTabsSession()
    }

    fun openNewTab(initialUrl: String = "", isIncognito: Boolean = false) {
        val newTab = BrowserTab(
            url = initialUrl,
            title = when {
                initialUrl.isNotBlank() -> extractDomainLabel(initialUrl)
                isIncognito -> "Private Tab"
                else -> "New Tab"
            },
            isIncognito = isIncognito
        )
        val currentActiveId = _uiState.value.activeTabId
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs + newTab,
                activeTabId = newTab.id,
                isTabStripExpanded = false,
                isOmniboxOpen = initialUrl.isBlank(),
                isBarMinimized = false,
                isMenuSheetOpen = false,
                readerArticle = null,
                navigationToken = state.navigationToken + 1
            )
        }
        hibernateBackgroundTabsIfNeeded(newTab.id, currentActiveId)
        persistOpenTabsSession()
    }

    fun openPrivateTab(initialUrl: String = "") {
        openNewTab(initialUrl = initialUrl, isIncognito = true)
    }

    fun reopenLastClosedTab() {
        val stack = _uiState.value.closedTabs
        if (stack.isEmpty()) return
        val restoredEntry = stack.first()
        val reopened = BrowserTab(
            url = restoredEntry.url,
            title = restoredEntry.title.ifBlank { extractDomainLabel(restoredEntry.url) },
            isDesktopMode = restoredEntry.isDesktopMode
        )
        val currentActiveId = _uiState.value.activeTabId
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs + reopened,
                activeTabId = reopened.id,
                closedTabs = state.closedTabs.drop(1),
                isTabStripExpanded = false,
                isMenuSheetOpen = false,
                readerArticle = null,
                navigationToken = state.navigationToken + 1
            )
        }
        hibernateBackgroundTabsIfNeeded(reopened.id, currentActiveId)
        persistOpenTabsSession()
    }

    fun openBackgroundTab(url: String) {
        val bgTab = BrowserTab(
            url = url,
            title = extractDomainLabel(url),
            isHibernated = true,
            isIncognito = _uiState.value.activeTab.isIncognito
        )
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs + bgTab,
                statusToast = "Opened in background tab"
            )
        }
        refreshMemorySnapshot()
        persistOpenTabsSession()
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
                isBarMinimized = false,
                readerArticle = null
            )
        }
        hibernateBackgroundTabsIfNeeded(tabId, prevActiveId)
        persistOpenTabsSession()
    }

    fun cycleTab(delta: Int) {
        val tabs = _uiState.value.tabs
        if (tabs.size <= 1) return
        val currentIdx = tabs.indexOfFirst { it.id == _uiState.value.activeTabId }.coerceAtLeast(0)
        val nextIdx = (currentIdx + delta).mod(tabs.size)
        selectTab(tabs[nextIdx].id)
    }

    fun closeTab(tabId: String) {
        val closingTab = _uiState.value.tabs.firstOrNull { it.id == tabId }
        poolManager.destroyTab(tabId)
        val remainingAfter = _uiState.value.tabs.filterNot { it.id == tabId }
        if (closingTab?.isIncognito == true && remainingAfter.none { it.isIncognito }) {
            poolManager.clearCookiesAndSessionStorage()
        }

        _uiState.update { state ->
            val updatedClosed = if (closingTab != null && !closingTab.isHome && !closingTab.isIncognito) {
                (listOf(
                    ClosedTabEntry(
                        title = closingTab.title,
                        url = closingTab.url,
                        isDesktopMode = closingTab.isDesktopMode
                    )
                ) + state.closedTabs).take(15)
            } else {
                state.closedTabs
            }

            if (remainingAfter.isEmpty()) {
                val fresh = BrowserTab()
                state.copy(
                    tabs = listOf(fresh),
                    activeTabId = fresh.id,
                    closedTabs = updatedClosed,
                    isTabStripExpanded = false,
                    readerArticle = null
                )
            } else {
                val newActive = if (state.activeTabId == tabId) remainingAfter.last().id else state.activeTabId
                state.copy(
                    tabs = remainingAfter,
                    activeTabId = newActive,
                    closedTabs = updatedClosed,
                    readerArticle = null
                )
            }
        }
        refreshMemorySnapshot()
        persistOpenTabsSession()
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
        persistOpenTabsSession()
    }

    fun adjustTextZoom(deltaPercent: Int) {
        updateSettings { current ->
            current.copy(textZoomPercent = (current.textZoomPercent + deltaPercent).coerceIn(75, 175))
        }
    }

    fun requestReaderMode() {
        val active = _uiState.value.activeTab
        if (active.isHome) return
        val webView = poolManager.get(active.id) ?: return
        _uiState.update { it.copy(isMenuSheetOpen = false) }
        extractReaderArticle(webView, active.url) { article ->
            if (article != null) {
                _uiState.update { it.copy(readerArticle = article) }
            } else {
                _uiState.update { it.copy(statusToast = "No readable article detected on this page") }
            }
        }
    }

    fun dismissReaderMode() {
        _uiState.update { it.copy(readerArticle = null) }
    }

    fun onTitleChanged(tabId: String, title: String) {
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { if (it.id == tabId) it.copy(title = title) else it }
            )
        }
        persistOpenTabsSession()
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
        persistOpenTabsSession()
    }

    fun onPageVisited(tabId: String, url: String, title: String, isIncognito: Boolean) {
        if (isIncognito || !_uiState.value.settings.saveHistoryEnabled) return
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

    fun onSystemLowMemory() {
        val activeId = _uiState.value.activeTabId
        val saved = poolManager.hibernateInactiveTabs(activeTabId = activeId, maxActiveWebViews = 1)
        poolManager.trimMemoryAndCaches(clearDiskCache = false)
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id in saved) tab.copy(isHibernated = true, savedWebState = saved[tab.id]) else tab
                }
            )
        }
        refreshMemorySnapshot()
    }

    // Download Manager actions
    fun requestDownload(
        url: String,
        userAgent: String? = null,
        contentDisposition: String? = null,
        mimeType: String? = null
    ) {
        val (fileName, resolvedMime, warningReason) = downloadManager.inspectDownloadRisk(
            url = url,
            contentDisposition = contentDisposition,
            mimeType = mimeType
        )
        if (warningReason != null) {
            _uiState.update {
                it.copy(
                    pendingDownloadPrompt = PendingDownloadPrompt(
                        url = url,
                        fileName = fileName,
                        mimeType = resolvedMime,
                        userAgent = userAgent,
                        isSuspicious = true,
                        warningReason = warningReason
                    )
                )
            }
        } else {
            downloadManager.enqueueDownload(
                url = url,
                fileName = fileName,
                mimeType = resolvedMime,
                isSuspicious = false,
                suspiciousReason = null,
                userAgent = userAgent
            )
            _uiState.update { it.copy(statusToast = "Downloading $fileName") }
        }
    }

    fun confirmPendingDownload(proceed: Boolean) {
        val pending = _uiState.value.pendingDownloadPrompt ?: return
        _uiState.update { it.copy(pendingDownloadPrompt = null) }
        if (proceed) {
            downloadManager.enqueueDownload(
                url = pending.url,
                fileName = pending.fileName,
                mimeType = pending.mimeType,
                isSuspicious = pending.isSuspicious,
                suspiciousReason = pending.warningReason,
                userAgent = pending.userAgent
            )
            _uiState.update { it.copy(statusToast = "Downloading ${pending.fileName}") }
        }
    }

    fun pauseDownload(id: String) = downloadManager.pauseDownload(id)
    fun resumeDownload(id: String) = downloadManager.resumeDownload(id)
    fun cancelDownload(id: String) = downloadManager.cancelDownload(id)
    fun removeDownload(id: String) = downloadManager.removeDownload(id)
    fun openDownload(item: DownloadItem) {
        if (!downloadManager.openDownloadedFile(item)) {
            _uiState.update { it.copy(statusToast = "No app installed to open ${item.fileName}") }
        }
    }

    // Per-site Permissions
    fun resolveSavedSitePermission(origin: String, types: List<SitePermissionType>): Boolean? {
        val normOrigin = origin.lowercase().removePrefix("www.")
        val entry = _uiState.value.sitePermissions.firstOrNull { it.origin == normOrigin } ?: return null
        val decisions = types.map { entry.permissions[it] }
        if (decisions.any { it == false }) return false
        if (decisions.all { it == true }) return true
        return null
    }

    fun showSitePermissionPrompt(request: PendingSitePermissionRequest) {
        _uiState.update { it.copy(pendingSitePermission = request) }
    }

    fun dismissSitePermissionPrompt() {
        _uiState.update { it.copy(pendingSitePermission = null) }
    }

    fun saveSitePermissionDecision(origin: String, types: List<SitePermissionType>, granted: Boolean) {
        val normOrigin = origin.lowercase().removePrefix("www.")
        val current = _uiState.value.sitePermissions.toMutableList()
        val idx = current.indexOfFirst { it.origin == normOrigin }
        val existingMap = if (idx >= 0) current[idx].permissions.toMutableMap() else mutableMapOf()
        types.forEach { existingMap[it] = granted }
        val updatedEntry = SitePermissionEntry(origin = normOrigin, permissions = existingMap)
        if (idx >= 0) current[idx] = updatedEntry else current.add(0, updatedEntry)
        viewModelScope.launch { settingsRepo.saveSitePermissions(current) }
    }

    fun updateSitePermission(origin: String, type: SitePermissionType, granted: Boolean) {
        saveSitePermissionDecision(origin, listOf(type), granted)
    }

    fun removeSitePermissionEntry(origin: String) {
        val next = _uiState.value.sitePermissions.filterNot { it.origin == origin }
        viewModelScope.launch { settingsRepo.saveSitePermissions(next) }
    }

    fun clearAllSitePermissions() {
        viewModelScope.launch { settingsRepo.saveSitePermissions(emptyList()) }
        _uiState.update { it.copy(statusToast = "Site permissions reset") }
    }

    // Safe Browsing & External Intents
    fun showSafeBrowsingAlert(alert: PendingSafeBrowsingAlert) {
        _uiState.update { it.copy(pendingSafeBrowsingAlert = alert) }
    }

    fun resolveSafeBrowsingAlert(proceedUnsafe: Boolean) {
        val alert = _uiState.value.pendingSafeBrowsingAlert ?: return
        _uiState.update { it.copy(pendingSafeBrowsingAlert = null) }
        if (proceedUnsafe) alert.onProceedUnsafe() else alert.onBackToSafety()
    }

    fun showExternalIntentPrompt(request: PendingExternalAppIntent) {
        _uiState.update { it.copy(pendingExternalIntent = request) }
    }

    fun dismissExternalIntentPrompt() {
        _uiState.update { it.copy(pendingExternalIntent = null) }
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

    fun setDashboardOpen(
        open: Boolean,
        destination: ControlDestination = _uiState.value.dashboardDestination
    ) {
        if (open) refreshMemorySnapshot()
        _uiState.update {
            it.copy(
                isDashboardOpen = open,
                dashboardDestination = destination,
                isMenuSheetOpen = false
            )
        }
    }

    fun setDashboardDestination(destination: ControlDestination) {
        if (destination == ControlDestination.SETTINGS_PERFORMANCE ||
            destination == ControlDestination.SETTINGS_HOME
        ) {
            refreshMemorySnapshot()
        }
        _uiState.update { it.copy(dashboardDestination = destination) }
    }

    fun navigateDashboardBack() {
        val current = _uiState.value.dashboardDestination
        val isSubSettings = current == ControlDestination.SETTINGS_NETWORK ||
            current == ControlDestination.SETTINGS_PRIVACY ||
            current == ControlDestination.SETTINGS_APPEARANCE ||
            current == ControlDestination.SETTINGS_PERFORMANCE ||
            current == ControlDestination.SETTINGS_PERMISSIONS
        if (isSubSettings) {
            _uiState.update { it.copy(dashboardDestination = ControlDestination.SETTINGS_HOME) }
        } else {
            _uiState.update { it.copy(isDashboardOpen = false) }
        }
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
        if (config.tunnelMode == TunnelMode.V2RAY &&
            !config.v2rayUseExternalCore &&
            V2RayUriParser.parse(config.v2rayShareUri) == null
        ) {
            _uiState.update { it.copy(statusToast = "Paste a valid V2Ray link (vless/vmess/trojan/ss)") }
            return
        }
        val normalized = if (config.tunnelMode != TunnelMode.DIRECT) {
            config.copy(lastProxyMode = config.tunnelMode)
        } else {
            config
        }
        _uiState.update { it.copy(settings = it.settings.copy(proxyConfig = normalized)) }
        viewModelScope.launch {
            settingsRepo.updateSettings { it.copy(proxyConfig = normalized) }
            proxyBridge.applyConfiguration(normalized, _uiState.value.settings.sshConfig)
            if (normalized.tunnelMode in listOf(
                    TunnelMode.HTTP,
                    TunnelMode.HTTPS,
                    TunnelMode.FTP,
                    TunnelMode.SOCKS5,
                    TunnelMode.V2RAY
                )
            ) {
                testSocks5Proxy(normalized)
            }
        }
    }

    fun toggleDirectProxyQuick() {
        val currentCfg = _uiState.value.settings.proxyConfig
        val nextMode = if (currentCfg.tunnelMode == TunnelMode.DIRECT) {
            currentCfg.effectiveResumeMode
        } else {
            TunnelMode.DIRECT
        }
        val nextCfg = currentCfg.copy(
            tunnelMode = nextMode,
            lastProxyMode = if (nextMode != TunnelMode.DIRECT) nextMode else if (currentCfg.tunnelMode != TunnelMode.DIRECT) currentCfg.tunnelMode else currentCfg.effectiveResumeMode
        )
        if (nextMode == TunnelMode.SSH_PROXY) {
            val sshCfg = _uiState.value.settings.sshConfig
            if (sshCfg.host.isBlank() || sshCfg.username.isBlank()) {
                _uiState.update {
                    it.copy(
                        isDashboardOpen = true,
                        dashboardDestination = ControlDestination.SETTINGS_NETWORK,
                        isMenuSheetOpen = false,
                        statusToast = "Configure SSH server details first"
                    )
                }
                return
            }
            connectSshTunnel(sshCfg)
            _uiState.update { it.copy(statusToast = "Switched to SSH SOCKS5") }
            return
        }
        if (nextMode == TunnelMode.V2RAY && !nextCfg.v2rayUseExternalCore &&
            V2RayUriParser.parse(nextCfg.v2rayShareUri) == null
        ) {
            _uiState.update {
                it.copy(
                    isDashboardOpen = true,
                    dashboardDestination = ControlDestination.SETTINGS_NETWORK,
                    isMenuSheetOpen = false,
                    statusToast = "Paste your V2Ray link first"
                )
            }
            return
        }
        applyProxyConfig(nextCfg)
        val label = if (nextMode == TunnelMode.DIRECT) "Direct mode" else "${nextMode.displayName} proxy active"
        _uiState.update { it.copy(statusToast = label) }
        val active = _uiState.value.activeTab
        if (!active.isHome) {
            poolManager.get(active.id)?.reload()
        }
    }

    fun connectSshTunnel(sshConfig: SshConfig) {
        val sshProxyConfig = _uiState.value.settings.proxyConfig.copy(
            tunnelMode = TunnelMode.SSH_PROXY,
            lastProxyMode = TunnelMode.SSH_PROXY
        )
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

    fun toggleAdBlockQuick(enabled: Boolean) {
        _uiState.update {
            it.copy(
                settings = it.settings.copy(adBlockEnabled = enabled),
                statusToast = if (enabled) "Ad & Tracker Shield on" else "Ad & Tracker Shield off"
            )
        }
        viewModelScope.launch {
            settingsRepo.updateSettings { it.copy(adBlockEnabled = enabled) }
        }
        val active = _uiState.value.activeTab
        if (!active.isHome) {
            poolManager.get(active.id)?.reload()
        }
    }

    // PWA Home Screen Pinning & Standalone App Mode
    fun openPwaStandalone(url: String, title: String) {
        val appTab = BrowserTab(
            url = url,
            title = title.ifBlank { extractDomainLabel(url) },
            isPwaStandalone = true
        )
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs + appTab,
                activeTabId = appTab.id,
                isPwaStandaloneMode = true,
                pwaAppTitle = title.ifBlank { extractDomainLabel(url) },
                isOmniboxOpen = false,
                isDashboardOpen = false,
                isMenuSheetOpen = false,
                navigationToken = state.navigationToken + 1
            )
        }
        persistOpenTabsSession()
    }

    fun exitPwaStandaloneToBrowser() {
        _uiState.update { it.copy(isPwaStandaloneMode = false) }
    }

    fun pinActiveTabAsPwa(customTitle: String) {
        val active = _uiState.value.activeTab
        if (active.url.isBlank()) return
        val app = getApplication<Application>()
        val favicon = poolManager.getFavicon(active.id)
        val title = customTitle.trim().ifBlank { active.title.ifBlank { extractDomainLabel(active.url) } }
        val requested = PwaShortcutHelper.requestPinPwaShortcut(
            context = app,
            title = title,
            url = active.url,
            favicon = favicon
        )
        _uiState.update {
            it.copy(
                isMenuSheetOpen = false,
                statusToast = if (requested) "Added \"$title\" to Home screen" else "Launcher pinning is unavailable on this device"
            )
        }
    }

    // Browser Extensions (Userscripts: CSS + JS)
    fun toggleExtension(id: String) {
        val next = _uiState.value.extensions.map { ext ->
            if (ext.id == id) ext.copy(enabled = !ext.enabled) else ext
        }
        viewModelScope.launch { settingsRepo.saveExtensions(next) }
        val active = _uiState.value.activeTab
        if (!active.isHome) {
            poolManager.get(active.id)?.reload()
        }
    }

    fun saveCustomExtension(
        name: String,
        description: String,
        matchPattern: String,
        cssCode: String,
        jsCode: String
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank() || (cssCode.isBlank() && jsCode.isBlank())) return
        val newExt = BrowserExtension(
            name = cleanName,
            description = description.trim().ifBlank { "Custom user script" },
            matchPattern = matchPattern.trim().ifBlank { "*" },
            cssCode = cssCode.trim(),
            jsCode = jsCode.trim(),
            enabled = true,
            isBuiltIn = false
        )
        val next = listOf(newExt) + _uiState.value.extensions
        viewModelScope.launch { settingsRepo.saveExtensions(next) }
        _uiState.update { it.copy(statusToast = "Extension \"$cleanName\" added") }
        val active = _uiState.value.activeTab
        if (!active.isHome) {
            poolManager.get(active.id)?.reload()
        }
    }

    fun deleteExtension(id: String) {
        val next = _uiState.value.extensions.filterNot { it.id == id && !it.isBuiltIn }
        viewModelScope.launch { settingsRepo.saveExtensions(next) }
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

    // ---- Tab Session Persistence ----

    fun saveSessionNow() {
        persistOpenTabsSession(force = true)
    }

    private fun persistOpenTabsSession(force: Boolean = false) {
        if (!isSessionRestored && !force) return
        val snap = _uiState.value
        if (!snap.settings.restoreTabsOnLaunch) return
        val persistable = snap.tabs.filterNot { it.isIncognito }
        val hasRealPages = persistable.any { !it.isHome }
        viewModelScope.launch(Dispatchers.IO) {
            if (persistable.isEmpty() || !hasRealPages) {
                settingsRepo.clearOpenTabsSession()
            } else {
                val activePersistId = if (persistable.any { it.id == snap.activeTabId }) {
                    snap.activeTabId
                } else {
                    persistable.last().id
                }
                settingsRepo.saveOpenTabsSession(
                    SavedTabSession(
                        tabs = persistable.map { tab ->
                            PersistedTabEntry(
                                id = tab.id,
                                title = tab.title,
                                url = tab.url,
                                isDesktopMode = tab.isDesktopMode,
                                isPwaStandalone = tab.isPwaStandalone,
                                lastActiveAt = tab.lastActiveAt
                            )
                        },
                        activeTabId = activePersistId
                    )
                )
            }
        }
    }

    // ---- Home Screen Favorites, Widgets & Wallpaper ----

    fun addHomeFavorite(title: String, rawUrl: String) {
        val cleanUrl = resolveUserInputToUrl(rawUrl, _uiState.value.settings)
        if (cleanUrl.isBlank()) return
        val label = title.trim().ifBlank { extractDomainLabel(cleanUrl) }
        val colorIdx = abs(cleanUrl.hashCode()) % 6
        val current = _uiState.value.homeFavorites
        if (current.any { it.url.equals(cleanUrl, ignoreCase = true) }) {
            _uiState.update { it.copy(statusToast = "\"$label\" is already on Home") }
            return
        }
        val next = current + HomeFavoriteSite(title = label, url = cleanUrl, colorIndex = colorIdx)
        _uiState.update { it.copy(homeFavorites = next, statusToast = "Added \"$label\" to Home") }
        viewModelScope.launch { settingsRepo.saveHomeFavorites(next) }
    }

    fun pinActiveTabToHome() {
        val active = _uiState.value.activeTab
        if (active.isHome) return
        _uiState.update { it.copy(isMenuSheetOpen = false) }
        addHomeFavorite(active.title, active.url)
    }

    fun removeHomeFavorite(id: String) {
        val next = _uiState.value.homeFavorites.filterNot { it.id == id }
        _uiState.update { it.copy(homeFavorites = next) }
        viewModelScope.launch { settingsRepo.saveHomeFavorites(next) }
    }

    fun updateGreetingText(text: String) {
        updateSettings { it.copy(homeGreetingText = text.trim().ifBlank { "Welcome back" }) }
    }

    fun toggleWidgetEnabled(id: String) {
        val next = _uiState.value.homeWidgets.map { w ->
            if (w.id == id) w.copy(enabled = !w.enabled) else w
        }
        _uiState.update { it.copy(homeWidgets = next) }
        viewModelScope.launch { settingsRepo.saveHomeWidgets(next) }
    }

    fun installAndEnableWidget(id: String) {
        val target = _uiState.value.homeWidgets.firstOrNull { it.id == id } ?: return
        val next = _uiState.value.homeWidgets.map { w ->
            if (w.id == id) w.copy(installedOffline = true, enabled = true) else w
        }
        _uiState.update { it.copy(homeWidgets = next) }
        viewModelScope.launch { settingsRepo.saveHomeWidgets(next) }

        when (target.type) {
            HomeWidgetType.WEATHER -> if (_uiState.value.weatherCache == null) refreshWeatherWidget()
            HomeWidgetType.MARKET_CHART -> {
                val symbol = extractJsonString(target.configJson, "symbol", "EUR/USD")
                if (!_uiState.value.marketCaches.containsKey(symbol)) refreshMarketWidget(symbol)
            }
            HomeWidgetType.PHOTO_FRAME -> {
                val file = HomeWidgetDataManager.getLocalFile(getApplication(), HomeWidgetDataManager.PHOTO_WIDGET_FILENAME)
                if (!file.exists()) refreshPhotoWidget()
            }
            HomeWidgetType.BATTERY_CPU,
            HomeWidgetType.MEMORY_RAM -> refreshTelemetryNow()
            else -> Unit
        }
    }

    fun uninstallWidgetOffline(id: String) {
        val target = _uiState.value.homeWidgets.firstOrNull { it.id == id } ?: return
        val next = _uiState.value.homeWidgets.map { w ->
            if (w.id == id) w.copy(installedOffline = false, enabled = false) else w
        }
        _uiState.update { it.copy(homeWidgets = next, statusToast = "${target.title} removed") }
        viewModelScope.launch { settingsRepo.saveHomeWidgets(next) }
    }

    fun moveWidget(id: String, delta: Int) {
        val enabledList = _uiState.value.homeWidgets.sortedBy { it.order }.toMutableList()
        val idx = enabledList.indexOfFirst { it.id == id }
        if (idx == -1) return
        val targetIdx = (idx + delta).coerceIn(0, enabledList.lastIndex)
        if (idx == targetIdx) return
        val item = enabledList.removeAt(idx)
        enabledList.add(targetIdx, item)
        val reindexed = enabledList.mapIndexed { i, w -> w.copy(order = i) }
        _uiState.update { it.copy(homeWidgets = reindexed) }
        viewModelScope.launch { settingsRepo.saveHomeWidgets(reindexed) }
    }

    fun toggleWidgetSpan(id: String) {
        val next = _uiState.value.homeWidgets.map { w ->
            if (w.id == id) w.copy(spanFullWidth = !w.spanFullWidth) else w
        }
        _uiState.update { it.copy(homeWidgets = next) }
        viewModelScope.launch { settingsRepo.saveHomeWidgets(next) }
    }

    fun updateWidgetConfig(id: String, configJson: String) {
        val next = _uiState.value.homeWidgets.map { w ->
            if (w.id == id) w.copy(configJson = configJson) else w
        }
        _uiState.update { it.copy(homeWidgets = next) }
        viewModelScope.launch { settingsRepo.saveHomeWidgets(next) }
    }

    fun refreshTelemetryNow() {
        val hw = DeviceTelemetryReader.read(getApplication())
        _uiState.update { it.copy(telemetry = hw) }
    }

    fun refreshWeatherWidget(cityOverride: String? = null) {
        val widget = _uiState.value.homeWidgets.firstOrNull { it.type == HomeWidgetType.WEATHER }
        val city = cityOverride?.trim()?.ifBlank { "Tehran" }
            ?: extractJsonString(widget?.configJson ?: "{}", "city", "Tehran")
        if (widget != null && cityOverride != null) {
            val newCfg = JSONObject().put("city", city).toString()
            updateWidgetConfig(widget.id, newCfg)
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingWidget = true) }
            val res = HomeWidgetDataManager.syncWeatherOffline(getApplication(), city) {
                proxyBridge.activeLocalHttpPort
            }
            res.onSuccess { snap ->
                _uiState.update {
                    it.copy(
                        isSyncingWidget = false,
                        weatherCache = snap,
                        statusToast = "Weather updated for ${snap.city}"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSyncingWidget = false,
                        statusToast = "Weather offline cache kept (${err.message ?: "no connection"})"
                    )
                }
            }
        }
    }

    fun refreshMarketWidget(symbolOverride: String? = null) {
        val widget = _uiState.value.homeWidgets.firstOrNull { it.type == HomeWidgetType.MARKET_CHART }
        val symbol = symbolOverride?.trim()?.uppercase()
            ?: extractJsonString(widget?.configJson ?: "{}", "symbol", "EUR/USD")
        if (widget != null && symbolOverride != null) {
            val newCfg = JSONObject().put("symbol", symbol).toString()
            updateWidgetConfig(widget.id, newCfg)
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingWidget = true) }
            val res = HomeWidgetDataManager.syncMarketChartOffline(getApplication(), symbol) {
                proxyBridge.activeLocalHttpPort
            }
            res.onSuccess { snap ->
                _uiState.update { state ->
                    state.copy(
                        isSyncingWidget = false,
                        marketCaches = state.marketCaches + (snap.symbol to snap),
                        statusToast = "${snap.symbol} chart cached for offline"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSyncingWidget = false,
                        statusToast = "Market sync failed (${err.message ?: "offline"})"
                    )
                }
            }
        }
    }

    fun refreshPhotoWidget() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingWidget = true) }
            val res = HomeWidgetDataManager.downloadRandomPhotoOffline(
                context = getApplication(),
                fileName = HomeWidgetDataManager.PHOTO_WIDGET_FILENAME
            ) {
                proxyBridge.activeLocalHttpPort
            }
            res.onSuccess { path ->
                val widget = _uiState.value.homeWidgets.firstOrNull { it.type == HomeWidgetType.PHOTO_FRAME }
                if (widget != null) {
                    val cfg = JSONObject().put("path", path).put("updatedAt", System.currentTimeMillis()).toString()
                    updateWidgetConfig(widget.id, cfg)
                }
                _uiState.update { it.copy(isSyncingWidget = false, statusToast = "Photo cached offline") }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isSyncingWidget = false, statusToast = "Photo download failed (${err.message ?: "offline"})")
                }
            }
        }
    }

    fun downloadRandomHomeWallpaper() {
        viewModelScope.launch {
            _uiState.update { it.copy(isDownloadingWallpaper = true) }
            val res = HomeWidgetDataManager.downloadRandomPhotoOffline(
                context = getApplication(),
                fileName = HomeWidgetDataManager.WALLPAPER_FILENAME
            ) {
                proxyBridge.activeLocalHttpPort
            }
            res.onSuccess { path ->
                updateSettings { it.copy(homeWallpaperPath = "$path?t=${System.currentTimeMillis()}") }
                _uiState.update { it.copy(isDownloadingWallpaper = false, statusToast = "Wallpaper saved offline") }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isDownloadingWallpaper = false, statusToast = "Wallpaper failed (${err.message ?: "offline"})")
                }
            }
        }
    }

    fun clearHomeWallpaper() {
        HomeWidgetDataManager.deleteLocalFile(getApplication(), HomeWidgetDataManager.WALLPAPER_FILENAME)
        updateSettings { it.copy(homeWallpaperPath = "") }
        _uiState.update { it.copy(statusToast = "Wallpaper cleared") }
    }

    private fun extractJsonString(raw: String, key: String, fallback: String): String {
        return runCatching { JSONObject(raw).optString(key).ifBlank { fallback } }.getOrDefault(fallback)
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

    fun clearCacheOnly() {
        poolManager.trimMemoryAndCaches(clearDiskCache = true)
        _uiState.update { it.copy(statusToast = "Page cache cleared") }
    }

    fun clearCookiesOnly() {
        poolManager.clearCookiesAndSessionStorage()
        _uiState.update { it.copy(statusToast = "Cookies & site storage cleared") }
    }

    fun panicWipeAllData() {
        viewModelScope.launch(Dispatchers.Main) {
            poolManager.wipeAllBrowsingData(getApplication())
            settingsRepo.clearHistory()
            settingsRepo.clearOpenTabsSession()
            lastRecordedHistoryUrl = ""
            val fresh = BrowserTab()
            _uiState.update { state ->
                state.copy(
                    tabs = listOf(fresh),
                    activeTabId = fresh.id,
                    closedTabs = emptyList(),
                    sessionStats = PrivacyStats(),
                    isDashboardOpen = false,
                    isMenuSheetOpen = false,
                    readerArticle = null,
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
        downloadManager.shutdown()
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
