package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.ActionMode
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import java.lang.ref.WeakReference
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ControlDestination
import com.example.model.JsDialogRequest
import com.example.model.PendingSitePermissionRequest
import com.example.model.ProxyStatus
import com.example.model.SitePermissionType
import com.example.pwa.PwaShortcutHelper
import com.example.ui.components.BrowserMenuSheet
import com.example.ui.components.DashboardScreen
import com.example.ui.components.FindInPageBar
import com.example.ui.components.LinkContextMenuDialog
import com.example.ui.components.OmniboxOverlay
import com.example.ui.components.ReaderModeOverlay
import com.example.ui.components.StartPageScreen
import com.example.ui.components.UnifiedOmniTabBar
import com.example.ui.theme.SayebanTheme
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import com.example.viewmodel.BrowserViewModel
import com.example.webview.SayebanWebViewHost

class MainActivity : ComponentActivity() {

    private val viewModel: BrowserViewModel by viewModels()
    private var activeFloatingActionModeRef: WeakReference<ActionMode>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            SayebanTheme {
                IBrowseApp(
                    viewModel = viewModel,
                    onFinishFloatingActionMode = ::finishActiveFloatingActionMode
                )
            }
        }
    }

    override fun onActionModeStarted(mode: ActionMode?) {
        super.onActionModeStarted(mode)
        if (mode != null && mode.type == ActionMode.TYPE_FLOATING) {
            activeFloatingActionModeRef = WeakReference(mode)
        }
    }

    override fun onActionModeFinished(mode: ActionMode?) {
        if (mode != null && activeFloatingActionModeRef?.get() === mode) {
            activeFloatingActionModeRef = null
        }
        super.onActionModeFinished(mode)
    }

    private fun finishActiveFloatingActionMode() {
        val mode = activeFloatingActionModeRef?.get()
        activeFloatingActionModeRef = null
        if (mode != null) {
            runCatching { mode.finish() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        viewModel.saveSessionNow()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            viewModel.onSystemLowMemory()
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val url = intent.dataString
            if (!url.isNullOrBlank()) {
                val isPwa = intent.getBooleanExtra(PwaShortcutHelper.EXTRA_PWA_MODE, false)
                val pwaTitle = intent.getStringExtra(PwaShortcutHelper.EXTRA_PWA_TITLE).orEmpty()
                if (isPwa) {
                    viewModel.openPwaStandalone(url, pwaTitle)
                } else {
                    viewModel.openNewTab(url)
                }
            }
        }
    }
}

@Composable
private fun IBrowseApp(
    viewModel: BrowserViewModel,
    onFinishFloatingActionMode: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val textToolbar = LocalTextToolbar.current
    var fullscreenVideoView by remember { mutableStateOf<View?>(null) }
    var showPwaInstallDialog by remember { mutableStateOf(false) }

    var pendingOsGrantCallback by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingOsDenyCallback by remember { mutableStateOf<(() -> Unit)?>(null) }

    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.isNotEmpty() && results.values.all { it }
        if (allGranted) {
            pendingOsGrantCallback?.invoke()
        } else {
            pendingOsDenyCallback?.invoke()
        }
        pendingOsGrantCallback = null
        pendingOsDenyCallback = null
    }

    fun grantWithOsCheck(
        types: List<SitePermissionType>,
        onGrant: () -> Unit,
        onDeny: () -> Unit
    ) {
        val needed = types.map { type ->
            when (type) {
                SitePermissionType.CAMERA -> Manifest.permission.CAMERA
                SitePermissionType.MICROPHONE -> Manifest.permission.RECORD_AUDIO
                SitePermissionType.LOCATION -> Manifest.permission.ACCESS_FINE_LOCATION
            }
        }.distinct().filter { perm ->
            ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
        }

        if (needed.isEmpty()) {
            onGrant()
        } else {
            pendingOsGrantCallback = onGrant
            pendingOsDenyCallback = onDeny
            runtimePermissionLauncher.launch(needed.toTypedArray())
        }
    }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.deliverFileChooserResult(uris)
    }

    LaunchedEffect(state.statusToast) {
        state.statusToast?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearStatusToast()
        }
    }

    val shouldHandleBack = fullscreenVideoView != null ||
        showPwaInstallDialog ||
        state.readerArticle != null ||
        state.isDashboardOpen ||
        state.isOmniboxOpen ||
        state.isFindInPageOpen ||
        state.isTabStripExpanded ||
        state.activeTab.canGoBack ||
        state.isPwaStandaloneMode

    BackHandler(enabled = shouldHandleBack) {
        when {
            fullscreenVideoView != null -> fullscreenVideoView = null
            showPwaInstallDialog -> showPwaInstallDialog = false
            state.readerArticle != null -> viewModel.dismissReaderMode()
            state.isDashboardOpen -> viewModel.navigateDashboardBack()
            state.isOmniboxOpen -> viewModel.setOmniboxOpen(false)
            state.isFindInPageOpen -> viewModel.setFindInPageOpen(false)
            state.isTabStripExpanded -> viewModel.toggleTabStripExpanded()
            state.activeTab.canGoBack -> viewModel.goBack()
            state.isPwaStandaloneMode -> viewModel.exitPwaStandaloneToBrowser()
        }
    }

    val activeTab = state.activeTab
    val isOverlayOpen = state.isOmniboxOpen ||
        state.isDashboardOpen ||
        state.isMenuSheetOpen ||
        state.readerArticle != null ||
        state.contextMenuTarget != null

    LaunchedEffect(isOverlayOpen, activeTab.id, activeTab.isHome) {
        if (textToolbar.status == TextToolbarStatus.Shown) {
            textToolbar.hide()
        }
        onFinishFloatingActionMode()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            if (!state.isOmniboxOpen && !state.isDashboardOpen && state.readerArticle == null && fullscreenVideoView == null) {
                if (state.isPwaStandaloneMode) {
                    PwaStandaloneHeader(
                        title = state.pwaAppTitle.ifBlank { activeTab.title },
                        onOpenInBrowser = viewModel::exitPwaStandaloneToBrowser,
                        onOpenMenu = { viewModel.setMenuSheetOpen(true) }
                    )
                } else {
                    UnifiedOmniTabBar(
                        tabs = state.tabs,
                        activeTab = activeTab,
                        closedTabsCount = state.closedTabs.size,
                        proxyStatus = state.proxyStatus,
                        isProxyEnabled = state.settings.proxyConfig.enabled,
                        isAdBlockEnabled = state.settings.adBlockEnabled,
                        totalBlockedCount = state.sessionStats.totalBlocked,
                        isTabStripExpanded = state.isTabStripExpanded,
                        isMinimized = state.isBarMinimized,
                        onExpandBar = { viewModel.setBarMinimized(false) },
                        onOpenOmnibox = { viewModel.setOmniboxOpen(true) },
                        onToggleTabStrip = viewModel::toggleTabStripExpanded,
                        onSelectTab = viewModel::selectTab,
                        onCloseTab = viewModel::closeTab,
                        onNewTab = { viewModel.openNewTab() },
                        onNewPrivateTab = { viewModel.openPrivateTab() },
                        onReopenClosedTab = viewModel::reopenLastClosedTab,
                        onCycleTab = viewModel::cycleTab,
                        onToggleDirectProxy = viewModel::toggleDirectProxyQuick,
                        onOpenDashboard = { viewModel.setDashboardOpen(true, ControlDestination.SETTINGS_HOME) },
                        onOpenMenu = { viewModel.setMenuSheetOpen(true) },
                        onBack = { viewModel.goBack() },
                        onReloadOrStop = viewModel::reloadOrStop
                    )
                }
            }

            AnimatedVisibility(visible = state.isFindInPageOpen && !state.isDashboardOpen && state.readerArticle == null) {
                FindInPageBar(
                    query = state.findQuery,
                    onQueryChange = viewModel::updateFindQuery,
                    onNext = viewModel::findNext,
                    onClose = { viewModel.setFindInPageOpen(false) }
                )
            }

            val unreachable = state.proxyStatus as? ProxyStatus.Unreachable
            AnimatedVisibility(visible = unreachable != null && !activeTab.isHome && !state.isDashboardOpen) {
                if (unreachable != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = StatusWarning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(
                                        R.string.socks5_fallback_hint,
                                        unreachable.targetHost,
                                        unreachable.targetPort
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { viewModel.setDashboardOpen(true, ControlDestination.SETTINGS_NETWORK) },
                                    modifier = Modifier.testTag("banner_socks5_settings")
                                ) {
                                    Text(stringResource(R.string.socks5_open_settings))
                                }
                                TextButton(
                                    onClick = { viewModel.disableProxyTemporarily() },
                                    modifier = Modifier.testTag("banner_direct_fallback")
                                ) {
                                    Text(stringResource(R.string.socks5_switch_direct))
                                }
                                TextButton(
                                    onClick = { viewModel.reconnectTunnelAndReload() },
                                    enabled = !state.isTestingProxy,
                                    modifier = Modifier.testTag("banner_reconnect_tunnel")
                                ) {
                                    if (state.isTestingProxy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text(stringResource(R.string.socks5_reconnect_btn))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (activeTab.isHome) {
                    StartPageScreen(
                        settings = state.settings,
                        favorites = state.homeFavorites,
                        widgets = state.homeWidgets,
                        telemetry = state.telemetry,
                        weatherCache = state.weatherCache,
                        marketCaches = state.marketCaches,
                        isSyncingWidget = state.isSyncingWidget,
                        isDownloadingWallpaper = state.isDownloadingWallpaper,
                        onNavigate = { viewModel.navigateToInput(it) },
                        onSelectSearchEngine = viewModel::setSearchEngine,
                        onAddFavorite = viewModel::addHomeFavorite,
                        onRemoveFavorite = viewModel::removeHomeFavorite,
                        onUpdateGreeting = viewModel::updateGreetingText,
                        onInstallAndEnableWidget = viewModel::installAndEnableWidget,
                        onToggleWidgetEnabled = viewModel::toggleWidgetEnabled,
                        onUninstallWidget = viewModel::uninstallWidgetOffline,
                        onMoveWidget = viewModel::moveWidget,
                        onToggleWidgetSpan = viewModel::toggleWidgetSpan,
                        onUpdateWidgetConfig = viewModel::updateWidgetConfig,
                        onRefreshWeather = viewModel::refreshWeatherWidget,
                        onRefreshMarket = viewModel::refreshMarketWidget,
                        onRefreshPhoto = viewModel::refreshPhotoWidget,
                        onDownloadWallpaper = viewModel::downloadRandomHomeWallpaper,
                        onToggleWallpaperDim = { dim ->
                            viewModel.updateSettings { it.copy(homeWallpaperDim = dim) }
                        },
                        onClearWallpaper = viewModel::clearHomeWallpaper
                    )
                } else {
                    SayebanWebViewHost(
                        tab = activeTab,
                        settings = state.settings,
                        poolManager = viewModel.poolManager,
                        navigationToken = state.navigationToken,
                        onTitleChanged = viewModel::onTitleChanged,
                        onUrlChanged = viewModel::onUrlChanged,
                        onPageVisited = viewModel::onPageVisited,
                        onProgressChanged = viewModel::onProgressChanged,
                        onBlockedResource = viewModel::onBlockedResource,
                        onTrackingParamsStripped = viewModel::onTrackingParamsStripped,
                        onScrollDirectionChanged = { scrollingDown ->
                            viewModel.setBarMinimized(scrollingDown)
                        },
                        onContextMenuRequested = viewModel::showContextMenu,
                        onJsDialog = viewModel::showJsDialog,
                        onFileChooserRequested = { callback ->
                            viewModel.registerFileChooserCallback(callback)
                            fileChooserLauncher.launch(arrayOf("*/*"))
                        },
                        onFullscreenVideoChanged = { view ->
                            fullscreenVideoView = view
                        },
                        onRendererCrashed = viewModel::onRendererCrashed,
                        onMainFrameError = viewModel::onMainFrameError,
                        onMainFrameSuccess = viewModel::onMainFrameSuccess,
                        onSafeBrowsingAlert = viewModel::showSafeBrowsingAlert,
                        onSitePermissionRequested = { origin, types, onGrant, onDeny ->
                            when (viewModel.resolveSavedSitePermission(origin, types)) {
                                false -> onDeny()
                                true -> grantWithOsCheck(types, onGrant, onDeny)
                                null -> viewModel.showSitePermissionPrompt(
                                    PendingSitePermissionRequest(
                                        origin = origin,
                                        requestedTypes = types,
                                        onGrant = { grantWithOsCheck(types, onGrant, onDeny) },
                                        onDeny = onDeny
                                    )
                                )
                            }
                        },
                        onExternalAppRequested = viewModel::showExternalIntentPrompt,
                        onDownloadRequested = { url, userAgent, contentDisposition, mimeType ->
                            viewModel.requestDownload(url, userAgent, contentDisposition, mimeType)
                        },
                        extensions = state.extensions,
                        onOpenNewTabRequested = { url -> viewModel.openNewTab(url) },
                        isOverlayActive = isOverlayOpen,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = state.isOmniboxOpen,
            enter = fadeIn(tween(130)),
            exit = fadeOut(tween(110))
        ) {
            OmniboxOverlay(
                initialUrl = activeTab.url,
                selectedSearchEngine = state.settings.searchEngine,
                bookmarks = state.bookmarks,
                onSelectSearchEngine = viewModel::setSearchEngine,
                onNavigate = viewModel::navigateToInput,
                onDismiss = { viewModel.setOmniboxOpen(false) }
            )
        }

        AnimatedVisibility(
            visible = state.readerArticle != null,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(110))
        ) {
            state.readerArticle?.let { article ->
                ReaderModeOverlay(
                    article = article,
                    onClose = viewModel::dismissReaderMode
                )
            }
        }

        AnimatedVisibility(
            visible = state.isDashboardOpen,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(120))
        ) {
            DashboardScreen(
                destination = state.dashboardDestination,
                activePageUrl = activeTab.url,
                settings = state.settings,
                sessionStats = state.sessionStats,
                proxyStatus = state.proxyStatus,
                isTestingProxy = state.isTestingProxy,
                memorySnapshot = state.memorySnapshot,
                webViewEngineInfo = state.webViewEngineInfo,
                bookmarks = state.bookmarks,
                history = state.history,
                credentials = state.credentials,
                downloads = state.downloads,
                sitePermissions = state.sitePermissions,
                extensions = state.extensions,
                onSelectDestination = viewModel::setDashboardDestination,
                onNavigateBack = viewModel::navigateDashboardBack,
                onClose = { viewModel.setDashboardOpen(false) },
                onNavigateUrl = viewModel::navigateToInput,
                onRemoveBookmark = viewModel::removeBookmark,
                onDeleteHistoryItem = viewModel::deleteHistoryItem,
                onClearHistory = viewModel::clearHistory,
                onSaveCredential = viewModel::saveCredential,
                onDeleteCredential = viewModel::deleteCredential,
                onAutofillCredential = viewModel::autofillActiveTab,
                onUpdateSettings = viewModel::updateSettings,
                onApplyProxy = viewModel::applyProxyConfig,
                onTestProxy = viewModel::testSocks5Proxy,
                onConnectSsh = viewModel::connectSshTunnel,
                onDisconnectTunnel = viewModel::disableProxyTemporarily,
                onTrimMemory = viewModel::trimMemoryNow,
                onClearCacheOnly = viewModel::clearCacheOnly,
                onClearCookiesOnly = viewModel::clearCookiesOnly,
                onPanicWipe = viewModel::panicWipeAllData,
                onPauseDownload = viewModel::pauseDownload,
                onResumeDownload = viewModel::resumeDownload,
                onCancelDownload = viewModel::cancelDownload,
                onRemoveDownload = viewModel::removeDownload,
                onOpenDownload = viewModel::openDownload,
                onUpdateSitePermission = viewModel::updateSitePermission,
                onRemoveSitePermission = viewModel::removeSitePermissionEntry,
                onClearSitePermissions = viewModel::clearAllSitePermissions,
                onToggleExtension = viewModel::toggleExtension,
                onSaveCustomExtension = viewModel::saveCustomExtension,
                onDeleteExtension = viewModel::deleteExtension,
                filterRulesCount = state.filterRulesCount,
                isUpdatingFilters = state.isUpdatingFilters,
                onUpdateFilterLists = viewModel::updateAdBlockFilters
            )
        }

        if (fullscreenVideoView != null) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        val videoView = fullscreenVideoView
                        if (videoView != null) {
                            (videoView.parent as? ViewGroup)?.removeView(videoView)
                            addView(
                                videoView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                        }
                    }
                }
            )
        }
    }

    if (state.isMenuSheetOpen) {
        val isBookmarked = state.bookmarks.any { it.url == activeTab.url }
        BrowserMenuSheet(
            activeTab = activeTab,
            settings = state.settings,
            proxyStatus = state.proxyStatus,
            totalBlockedCount = state.sessionStats.totalBlocked,
            enabledExtensionsCount = state.extensions.count { it.enabled },
            isBookmarked = isBookmarked,
            canReopenClosed = state.closedTabs.isNotEmpty(),
            onDismiss = { viewModel.setMenuSheetOpen(false) },
            onNewTab = { viewModel.openNewTab() },
            onNewPrivateTab = { viewModel.openPrivateTab() },
            onReopenClosedTab = viewModel::reopenLastClosedTab,
            onForward = viewModel::goForward,
            onReload = viewModel::reloadOrStop,
            onToggleBookmark = viewModel::toggleBookmarkForActiveTab,
            onShareUrl = {
                if (activeTab.url.isNotBlank()) {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, activeTab.url)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share URL"))
                }
            },
            onToggleDesktopMode = viewModel::toggleDesktopMode,
            onToggleForceDarkWeb = { dark ->
                viewModel.updateSettings { it.copy(forceDarkWebContent = dark) }
            },
            onAdjustTextZoom = viewModel::adjustTextZoom,
            onOpenReaderMode = viewModel::requestReaderMode,
            onOpenFindInPage = { viewModel.setFindInPageOpen(true) },
            onPinToHome = viewModel::pinActiveTabToHome,
            onInstallPwa = {
                viewModel.setMenuSheetOpen(false)
                showPwaInstallDialog = true
            },
            onToggleDirectProxy = viewModel::toggleDirectProxyQuick,
            onToggleAdBlock = viewModel::toggleAdBlockQuick,
            onOpenDestination = { dest -> viewModel.setDashboardOpen(true, dest) }
        )
    }

    if (showPwaInstallDialog && !activeTab.isHome) {
        val defaultName = remember(activeTab.id, activeTab.title, activeTab.url) {
            activeTab.title.ifBlank { BrowserViewModel.extractDomainLabel(activeTab.url) }
        }
        var pwaAppName by remember(defaultName) { mutableStateOf(defaultName) }
        AlertDialog(
            onDismissRequest = { showPwaInstallDialog = false },
            title = { Text(stringResource(R.string.install_pwa_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pwaAppName,
                        onValueChange = { pwaAppName = it },
                        label = { Text(stringResource(R.string.install_pwa_app_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("pwa_name_input")
                    )
                    Text(
                        text = BrowserViewModel.extractDomainLabel(activeTab.url),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.pinActiveTabAsPwa(pwaAppName)
                        showPwaInstallDialog = false
                    },
                    enabled = pwaAppName.isNotBlank(),
                    modifier = Modifier.testTag("pwa_install_confirm_button")
                ) {
                    Text(stringResource(R.string.install_pwa_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPwaInstallDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    state.contextMenuTarget?.let { target ->
        LinkContextMenuDialog(
            target = target,
            onDismiss = viewModel::dismissContextMenu,
            onOpenInNewTab = { url -> viewModel.openNewTab(url) },
            onOpenInBackgroundTab = { url -> viewModel.openBackgroundTab(url) },
            onCopyUrl = { url ->
                clipboard.setText(AnnotatedString(url))
                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
            },
            onShareUrl = { url ->
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, url)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share link"))
            },
            onDownloadUrl = { url ->
                viewModel.requestDownload(url)
            }
        )
    }

    state.pendingJsDialog?.let { req ->
        JsBridgeDialog(
            request = req,
            onDone = viewModel::clearJsDialog
        )
    }

    state.pendingSafeBrowsingAlert?.let { alert ->
        AlertDialog(
            onDismissRequest = { viewModel.resolveSafeBrowsingAlert(false) },
            title = { Text(stringResource(R.string.safe_browsing_alert_title), color = StatusError) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(alert.threatDescription)
                    Text(
                        text = alert.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.resolveSafeBrowsingAlert(false) },
                    modifier = Modifier.testTag("safebrowsing_back_btn")
                ) {
                    Text(stringResource(R.string.safe_browsing_back_btn))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.resolveSafeBrowsingAlert(true) },
                    modifier = Modifier.testTag("safebrowsing_proceed_btn")
                ) {
                    Text(stringResource(R.string.safe_browsing_proceed_btn), color = StatusWarning)
                }
            }
        )
    }

    state.pendingSitePermission?.let { req ->
        val labels = req.requestedTypes.joinToString(", ") { it.label }
        AlertDialog(
            onDismissRequest = {
                viewModel.saveSitePermissionDecision(req.origin, req.requestedTypes, false)
                req.onDeny()
                viewModel.dismissSitePermissionPrompt()
            },
            title = { Text(stringResource(R.string.site_perm_title)) },
            text = {
                Text("${req.origin} requests access to: $labels")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.saveSitePermissionDecision(req.origin, req.requestedTypes, true)
                        req.onGrant()
                        viewModel.dismissSitePermissionPrompt()
                    },
                    modifier = Modifier.testTag("site_perm_allow_btn")
                ) {
                    Text(stringResource(R.string.site_perm_allow))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.saveSitePermissionDecision(req.origin, req.requestedTypes, false)
                        req.onDeny()
                        viewModel.dismissSitePermissionPrompt()
                    },
                    modifier = Modifier.testTag("site_perm_deny_btn")
                ) {
                    Text(stringResource(R.string.site_perm_deny))
                }
            }
        )
    }

    state.pendingExternalIntent?.let { req ->
        AlertDialog(
            onDismissRequest = viewModel::dismissExternalIntentPrompt,
            title = { Text(stringResource(R.string.external_app_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Target: ${req.targetLabel}")
                    Text(
                        text = req.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        runCatching { context.startActivity(req.intent) }
                            .onFailure {
                                Toast.makeText(context, "No app available to open this link", Toast.LENGTH_SHORT).show()
                            }
                        viewModel.dismissExternalIntentPrompt()
                    },
                    modifier = Modifier.testTag("external_app_open_btn")
                ) {
                    Text(stringResource(R.string.external_app_open_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissExternalIntentPrompt) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    state.pendingDownloadPrompt?.let { pending ->
        AlertDialog(
            onDismissRequest = { viewModel.confirmPendingDownload(false) },
            title = { Text(stringResource(R.string.suspicious_download_title), color = StatusWarning) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(pending.fileName, style = MaterialTheme.typography.titleSmall)
                    Text(pending.warningReason.orEmpty())
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.confirmPendingDownload(true) },
                    modifier = Modifier.testTag("download_proceed_risky_btn")
                ) {
                    Text(stringResource(R.string.suspicious_download_btn), color = StatusWarning)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.confirmPendingDownload(false) }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun JsBridgeDialog(
    request: JsDialogRequest,
    onDone: () -> Unit
) {
    var promptInput by remember(request) {
        mutableStateOf((request as? JsDialogRequest.Prompt)?.defaultValue.orEmpty())
    }

    AlertDialog(
        onDismissRequest = {
            request.onDismiss()
            onDone()
        },
        title = { Text("Page Notice") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(request.message)
                if (request is JsDialogRequest.Prompt) {
                    OutlinedTextField(
                        value = promptInput,
                        onValueChange = { promptInput = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when (request) {
                        is JsDialogRequest.Alert -> request.onConfirm()
                        is JsDialogRequest.Confirm -> request.onConfirm()
                        is JsDialogRequest.Prompt -> request.onConfirm(promptInput)
                    }
                    onDone()
                }
            ) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = if (request !is JsDialogRequest.Alert) {
            {
                TextButton(
                    onClick = {
                        request.onDismiss()
                        onDone()
                    }
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        } else null
    )
}

@Composable
private fun PwaStandaloneHeader(
    title: String,
    onOpenInBrowser: () -> Unit,
    onOpenMenu: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title.ifBlank { "Web App" },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onOpenInBrowser,
                modifier = Modifier.testTag("pwa_open_in_browser_button")
            ) {
                androidx.compose.material3.Icon(
                    imageVector = Icons.Rounded.OpenInBrowser,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.pwa_open_in_browser))
            }
            androidx.compose.material3.IconButton(
                onClick = onOpenMenu,
                modifier = Modifier.size(36.dp)
            ) {
                androidx.compose.material3.Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.menu_button_cd),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
