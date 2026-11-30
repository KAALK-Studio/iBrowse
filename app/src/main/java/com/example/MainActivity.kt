package com.example

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.JsDialogRequest
import com.example.model.ProxyStatus
import com.example.ui.components.BrowserMenuSheet
import com.example.ui.components.DashboardScreen
import com.example.ui.components.FindInPageBar
import com.example.ui.components.LinkContextMenuDialog
import com.example.ui.components.OmniboxOverlay
import com.example.ui.components.StartPageScreen
import com.example.ui.components.UnifiedOmniTabBar
import com.example.ui.theme.SayebanTheme
import com.example.ui.theme.StatusWarning
import com.example.viewmodel.BrowserViewModel
import com.example.webview.SayebanWebViewHost
import com.example.webview.triggerSystemDownload

class MainActivity : ComponentActivity() {

    private val viewModel: BrowserViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            SayebanTheme {
                IBrowseApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val url = intent.dataString
            if (!url.isNullOrBlank()) {
                viewModel.openNewTab(url)
            }
        }
    }
}

@Composable
private fun IBrowseApp(viewModel: BrowserViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var fullscreenVideoView by remember { mutableStateOf<View?>(null) }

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
        state.isDashboardOpen ||
        state.isOmniboxOpen ||
        state.isFindInPageOpen ||
        state.isTabStripExpanded ||
        state.activeTab.canGoBack

    BackHandler(enabled = shouldHandleBack) {
        when {
            fullscreenVideoView != null -> fullscreenVideoView = null
            state.isDashboardOpen -> viewModel.setDashboardOpen(false)
            state.isOmniboxOpen -> viewModel.setOmniboxOpen(false)
            state.isFindInPageOpen -> viewModel.setFindInPageOpen(false)
            state.isTabStripExpanded -> viewModel.toggleTabStripExpanded()
            else -> viewModel.goBack()
        }
    }

    val activeTab = state.activeTab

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
            if (!state.isOmniboxOpen && !state.isDashboardOpen && fullscreenVideoView == null) {
                UnifiedOmniTabBar(
                    tabs = state.tabs,
                    activeTab = activeTab,
                    proxyStatus = state.proxyStatus,
                    totalBlockedCount = state.sessionStats.totalBlocked,
                    isTabStripExpanded = state.isTabStripExpanded,
                    isMinimized = state.isBarMinimized,
                    onExpandBar = { viewModel.setBarMinimized(false) },
                    onOpenOmnibox = { viewModel.setOmniboxOpen(true) },
                    onToggleTabStrip = viewModel::toggleTabStripExpanded,
                    onSelectTab = viewModel::selectTab,
                    onCloseTab = viewModel::closeTab,
                    onNewTab = { viewModel.openNewTab() },
                    onCycleTab = viewModel::cycleTab,
                    onOpenDashboard = { viewModel.setDashboardOpen(true, 0) },
                    onOpenMenu = { viewModel.setMenuSheetOpen(true) },
                    onBack = { viewModel.goBack() },
                    onReloadOrStop = viewModel::reloadOrStop
                )
            }

            AnimatedVisibility(visible = state.isFindInPageOpen && !state.isDashboardOpen) {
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
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.7f))
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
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
                                    onClick = { viewModel.setDashboardOpen(true, 0) },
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
                        onNavigate = { viewModel.navigateToInput(it) }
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
            visible = state.isDashboardOpen,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(120))
        ) {
            DashboardScreen(
                selectedTabIndex = state.dashboardTabIndex,
                activePageUrl = activeTab.url,
                settings = state.settings,
                sessionStats = state.sessionStats,
                proxyStatus = state.proxyStatus,
                isTestingProxy = state.isTestingProxy,
                memorySnapshot = state.memorySnapshot,
                bookmarks = state.bookmarks,
                history = state.history,
                credentials = state.credentials,
                onSelectTabIndex = viewModel::setDashboardTabIndex,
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
                onPanicWipe = viewModel::panicWipeAllData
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
            isBookmarked = isBookmarked,
            onDismiss = { viewModel.setMenuSheetOpen(false) },
            onNewTab = { viewModel.openNewTab() },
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
            onOpenFindInPage = { viewModel.setFindInPageOpen(true) },
            onOpenDashboardTab = { tabIdx -> viewModel.setDashboardOpen(true, tabIdx) }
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
                triggerSystemDownload(context, url)
            }
        )
    }

    state.pendingJsDialog?.let { req ->
        JsBridgeDialog(
            request = req,
            onDone = viewModel::clearJsDialog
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
