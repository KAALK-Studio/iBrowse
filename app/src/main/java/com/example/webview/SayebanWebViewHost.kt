package com.example.webview

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.SafeBrowsingResponseCompat
import androidx.webkit.ScriptHandler
import androidx.webkit.WebResourceErrorCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewClientCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.model.BrowserExtension
import com.example.model.BrowserSettings
import com.example.model.BrowserTab
import com.example.model.ContextMenuTarget
import com.example.model.JsDialogRequest
import com.example.model.PendingExternalAppIntent
import com.example.model.PendingSafeBrowsingAlert
import com.example.model.ReaderArticle
import com.example.model.SitePermissionType
import com.example.privacy.AdBlockerEngine
import com.example.privacy.BlockCategory
import com.example.privacy.BlockCheckResult
import com.example.privacy.ExtensionEngine
import org.json.JSONObject
import org.json.JSONTokener

private class WebViewTagState(
    var lastNavigationToken: Long = -1L,
    var lastSettingsHash: Int = 0,
    var lastDocumentStartHash: Int = 0,
    var documentStartScriptHandler: ScriptHandler? = null
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SayebanWebViewHost(
    tab: BrowserTab,
    settings: BrowserSettings,
    poolManager: WebViewPoolManager,
    navigationToken: Long,
    onTitleChanged: (String, String) -> Unit,
    onUrlChanged: (String, String, Boolean, Boolean) -> Unit,
    onPageVisited: (String, String, String, Boolean) -> Unit,
    onProgressChanged: (String, Int, Boolean) -> Unit,
    onBlockedResource: (String, BlockCategory) -> Unit,
    onTrackingParamsStripped: (String, Int) -> Unit,
    onScrollDirectionChanged: (isScrollingDown: Boolean) -> Unit,
    onContextMenuRequested: (ContextMenuTarget) -> Unit,
    onJsDialog: (JsDialogRequest) -> Unit,
    onFileChooserRequested: (ValueCallback<Array<Uri>>) -> Unit,
    onFullscreenVideoChanged: (View?) -> Unit,
    onRendererCrashed: (String) -> Unit,
    onMainFrameError: (String, Int) -> Unit = { _, _ -> },
    onMainFrameSuccess: (String) -> Unit = {},
    onSafeBrowsingAlert: (PendingSafeBrowsingAlert) -> Unit = {},
    onSitePermissionRequested: (
        origin: String,
        types: List<SitePermissionType>,
        onGrant: () -> Unit,
        onDeny: () -> Unit
    ) -> Unit = { _, _, _, onDeny -> onDeny() },
    onExternalAppRequested: (PendingExternalAppIntent) -> Unit = {},
    onDownloadRequested: (
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ) -> Unit = { _, _, _, _ -> },
    extensions: List<BrowserExtension> = emptyList(),
    onOpenNewTabRequested: (String) -> Unit = {},
    isOverlayActive: Boolean = false,
    modifier: Modifier = Modifier
) {
    val currentTab by rememberUpdatedState(tab)
    val currentSettings by rememberUpdatedState(settings)
    val currentExtensions by rememberUpdatedState(extensions)
    val currentOnOpenNewTab by rememberUpdatedState(onOpenNewTabRequested)

    val privacyHeaders = remember(settings.antiFingerprintEnabled) {
        if (settings.antiFingerprintEnabled) {
            mapOf("DNT" to "1", "Sec-GPC" to "1")
        } else {
            emptyMap()
        }
    }

    val dynamicSettingsHash = remember(
        settings.strictNoCookies,
        settings.blockThirdPartyCookies,
        settings.forceDarkWebContent,
        settings.safeBrowsingEnabled,
        settings.blockAutoplay,
        settings.textZoomPercent,
        settings.adBlockEnabled,
        settings.aggressiveAdBlock,
        settings.blockPopups,
        settings.blockCookieBanners,
        settings.antiFingerprintEnabled,
        settings.ecoGpuMode,
        tab.isIncognito
    ) {
        var h = settings.strictNoCookies.hashCode()
        h = 31 * h + settings.blockThirdPartyCookies.hashCode()
        h = 31 * h + settings.forceDarkWebContent.hashCode()
        h = 31 * h + settings.safeBrowsingEnabled.hashCode()
        h = 31 * h + settings.blockAutoplay.hashCode()
        h = 31 * h + settings.textZoomPercent
        h = 31 * h + settings.adBlockEnabled.hashCode()
        h = 31 * h + settings.aggressiveAdBlock.hashCode()
        h = 31 * h + settings.blockPopups.hashCode()
        h = 31 * h + settings.blockCookieBanners.hashCode()
        h = 31 * h + settings.antiFingerprintEnabled.hashCode()
        h = 31 * h + settings.ecoGpuMode.hashCode()
        h = 31 * h + tab.isIncognito.hashCode()
        h
    }

    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { context ->
            val container = FrameLayout(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            val webView = obtainOrCreateWebView(
                context = context,
                tab = currentTab,
                settings = currentSettings,
                dynamicSettingsHash = dynamicSettingsHash,
                poolManager = poolManager,
                privacyHeaders = privacyHeaders,
                getTab = { currentTab },
                getSettings = { currentSettings },
                getExtensions = { currentExtensions },
                onTitleChanged = onTitleChanged,
                onUrlChanged = onUrlChanged,
                onPageVisited = onPageVisited,
                onProgressChanged = onProgressChanged,
                onBlockedResource = onBlockedResource,
                onTrackingParamsStripped = onTrackingParamsStripped,
                onScrollDirectionChanged = onScrollDirectionChanged,
                onContextMenuRequested = onContextMenuRequested,
                onJsDialog = onJsDialog,
                onFileChooserRequested = onFileChooserRequested,
                onFullscreenVideoChanged = onFullscreenVideoChanged,
                onRendererCrashed = onRendererCrashed,
                onMainFrameError = onMainFrameError,
                onMainFrameSuccess = onMainFrameSuccess,
                onSafeBrowsingAlert = onSafeBrowsingAlert,
                onSitePermissionRequested = onSitePermissionRequested,
                onExternalAppRequested = onExternalAppRequested,
                onDownloadRequested = onDownloadRequested,
                onOpenNewTabRequested = { url -> currentOnOpenNewTab(url) }
            )
            poolManager.detachFromParent(webView)
            container.addView(
                webView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            container
        },
        update = { container ->
            val existing = poolManager.get(tab.id)
            val webView = if (existing != null) {
                val tagState = (existing.tag as? WebViewTagState) ?: WebViewTagState().also { existing.tag = it }
                if (tagState.lastSettingsHash != dynamicSettingsHash) {
                    applyDynamicWebSettings(existing, tab, settings)
                    tagState.lastSettingsHash = dynamicSettingsHash
                }
                existing
            } else {
                obtainOrCreateWebView(
                    context = container.context,
                    tab = tab,
                    settings = settings,
                    dynamicSettingsHash = dynamicSettingsHash,
                    poolManager = poolManager,
                    privacyHeaders = privacyHeaders,
                    getTab = { currentTab },
                    getSettings = { currentSettings },
                    getExtensions = { currentExtensions },
                    onTitleChanged = onTitleChanged,
                    onUrlChanged = onUrlChanged,
                    onPageVisited = onPageVisited,
                    onProgressChanged = onProgressChanged,
                    onBlockedResource = onBlockedResource,
                    onTrackingParamsStripped = onTrackingParamsStripped,
                    onScrollDirectionChanged = onScrollDirectionChanged,
                    onContextMenuRequested = onContextMenuRequested,
                    onJsDialog = onJsDialog,
                    onFileChooserRequested = onFileChooserRequested,
                    onFullscreenVideoChanged = onFullscreenVideoChanged,
                    onRendererCrashed = onRendererCrashed,
                    onMainFrameError = onMainFrameError,
                    onMainFrameSuccess = onMainFrameSuccess,
                    onSafeBrowsingAlert = onSafeBrowsingAlert,
                    onSitePermissionRequested = onSitePermissionRequested,
                    onExternalAppRequested = onExternalAppRequested,
                    onDownloadRequested = onDownloadRequested,
                    onOpenNewTabRequested = { url -> currentOnOpenNewTab(url) }
                )
            }

            if (container.childCount == 0 || container.getChildAt(0) !== webView) {
                for (i in 0 until container.childCount) {
                    val existingChild = container.getChildAt(i)
                    if (existingChild?.hasFocus() == true) {
                        existingChild.clearFocus()
                    }
                }
                container.removeAllViews()
                poolManager.detachFromParent(webView)
                container.addView(
                    webView,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }

            if (isOverlayActive) {
                if (webView.hasFocus()) {
                    webView.clearFocus()
                }
                webView.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            } else {
                webView.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            }

            val tagState = (webView.tag as? WebViewTagState) ?: WebViewTagState().also { webView.tag = it }
            if (tagState.lastNavigationToken != navigationToken && tab.url.isNotBlank()) {
                tagState.lastNavigationToken = navigationToken
                val (cleanUrl, stripped) = if (settings.stripTrackingParams) {
                    AdBlockerEngine.stripTrackingParameters(tab.url)
                } else {
                    tab.url to 0
                }
                if (stripped > 0) {
                    onTrackingParamsStripped(tab.id, stripped)
                }
                if (webView.url != cleanUrl) {
                    webView.loadUrl(cleanUrl, privacyHeaders)
                }
            }
        },
        onRelease = { container ->
            for (i in 0 until container.childCount) {
                val child = container.getChildAt(i)
                if (child?.hasFocus() == true) {
                    child.clearFocus()
                }
            }
            container.removeAllViews()
        }
    )

    DisposableEffect(tab.id) {
        poolManager.get(tab.id)?.let { wv ->
            wv.onResume()
            poolManager.setForegroundPriority(tab.id)
        }
        onDispose {
            poolManager.get(tab.id)?.let { wv ->
                if (wv.hasFocus()) {
                    wv.clearFocus()
                }
                wv.onPause()
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun obtainOrCreateWebView(
    context: Context,
    tab: BrowserTab,
    settings: BrowserSettings,
    dynamicSettingsHash: Int,
    poolManager: WebViewPoolManager,
    privacyHeaders: Map<String, String>,
    getTab: () -> BrowserTab,
    getSettings: () -> BrowserSettings,
    getExtensions: () -> List<BrowserExtension>,
    onTitleChanged: (String, String) -> Unit,
    onUrlChanged: (String, String, Boolean, Boolean) -> Unit,
    onPageVisited: (String, String, String, Boolean) -> Unit,
    onProgressChanged: (String, Int, Boolean) -> Unit,
    onBlockedResource: (String, BlockCategory) -> Unit,
    onTrackingParamsStripped: (String, Int) -> Unit,
    onScrollDirectionChanged: (Boolean) -> Unit,
    onContextMenuRequested: (ContextMenuTarget) -> Unit,
    onJsDialog: (JsDialogRequest) -> Unit,
    onFileChooserRequested: (ValueCallback<Array<Uri>>) -> Unit,
    onFullscreenVideoChanged: (View?) -> Unit,
    onRendererCrashed: (String) -> Unit,
    onMainFrameError: (String, Int) -> Unit,
    onMainFrameSuccess: (String) -> Unit,
    onSafeBrowsingAlert: (PendingSafeBrowsingAlert) -> Unit,
    onSitePermissionRequested: (String, List<SitePermissionType>, () -> Unit, () -> Unit) -> Unit,
    onExternalAppRequested: (PendingExternalAppIntent) -> Unit,
    onDownloadRequested: (String, String?, String?, String?) -> Unit,
    onOpenNewTabRequested: (String) -> Unit
): WebView {
    poolManager.get(tab.id)?.let {
        return it
    }

    val webView = WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        isFocusable = true
        isFocusableInTouchMode = true
        tag = WebViewTagState(lastSettingsHash = dynamicSettingsHash)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        }

        configureCoreWebSettings(this, tab, settings)
        applyDynamicWebSettings(this, tab, settings)

        setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            val dy = scrollY - oldScrollY
            if (scrollY <= 8) {
                onScrollDirectionChanged(false)
            } else if (dy > 20) {
                onScrollDirectionChanged(true)
            } else if (dy < -16) {
                onScrollDirectionChanged(false)
            }
        }

        // Chrome-style long-press link / image context menu
        setOnLongClickListener { view ->
            val wv = view as? WebView ?: return@setOnLongClickListener false
            val hit = wv.hitTestResult
            when (hit.type) {
                WebView.HitTestResult.SRC_ANCHOR_TYPE,
                WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                    val handler = Handler(Looper.getMainLooper()) { msg ->
                        val linkUrl = msg.data.getString("url") ?: hit.extra
                        val imgUrl = msg.data.getString("src")
                        val title = msg.data.getString("title")
                        if (!linkUrl.isNullOrBlank() || !imgUrl.isNullOrBlank()) {
                            onContextMenuRequested(
                                ContextMenuTarget(
                                    linkUrl = linkUrl,
                                    imageUrl = imgUrl,
                                    title = title
                                )
                            )
                        }
                        true
                    }
                    val msg = Message.obtain(handler)
                    wv.requestFocusNodeHref(msg)
                    true
                }
                WebView.HitTestResult.IMAGE_TYPE -> {
                    val imgUrl = hit.extra
                    if (!imgUrl.isNullOrBlank()) {
                        onContextMenuRequested(ContextMenuTarget(imageUrl = imgUrl))
                        true
                    } else false
                }
                else -> false
            }
        }

        setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            if (!url.isNullOrBlank()) {
                onDownloadRequested(url, userAgent, contentDisposition, mimeType)
            }
        }

        webViewClient = object : WebViewClientCompat() {
            @Volatile
            private var currentPageHost: String? = runCatching { Uri.parse(tab.url).host }.getOrNull()

            @Volatile
            private var hadMainFrameError: Boolean = false

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val cfg = getSettings()
                if (!cfg.adBlockEnabled) return null
                val reqUrl = request?.url?.toString() ?: return null
                val result = AdBlockerEngine.evaluateRequest(
                    requestUrl = reqUrl,
                    pageHost = currentPageHost,
                    adBlockEnabled = true,
                    aggressiveMode = cfg.aggressiveAdBlock
                )
                if (result.category != BlockCategory.NONE) {
                    onBlockedResource(getTab().id, result.category)
                    return AdBlockerEngine.emptyBlockedResponse(reqUrl)
                }
                return null
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val uri = request.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: return false
                if (scheme == "http" || scheme == "https") {
                    var target = uri.toString()
                    val cfg = getSettings()
                    if (cfg.httpsUpgradeEnabled && scheme == "http") {
                        val host = uri.host?.lowercase().orEmpty()
                        if (host != "localhost" && !host.startsWith("127.") && !host.startsWith("192.168.")) {
                            target = "https://" + target.removePrefix("http://")
                        }
                    }
                    if (cfg.stripTrackingParams) {
                        val (cleaned, count) = AdBlockerEngine.stripTrackingParameters(target)
                        if (count > 0) {
                            onTrackingParamsStripped(getTab().id, count)
                            target = cleaned
                        }
                    }
                    if (target != uri.toString()) {
                        view.loadUrl(target, privacyHeaders)
                        return true
                    }
                    return false
                }

                // Allow safe internal browser pseudo-schemes; block silent external app hijacking
                if (scheme == "about" || scheme == "data" || scheme == "blob") {
                    return false
                }
                if (scheme == "javascript") {
                    return true
                }

                runCatching {
                    val intent = if (scheme == "intent") {
                        Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
                    } else {
                        Intent(Intent.ACTION_VIEW, uri)
                    }
                    // Strip dangerous intent fields before prompting user
                    intent.selector = null
                    intent.component = null
                    intent.addCategory(Intent.CATEGORY_BROWSABLE)
                    intent.flags = intent.flags and
                        Intent.FLAG_GRANT_READ_URI_PERMISSION.inv() and
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION.inv()
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

                    val targetLabel = intent.`package`
                        ?: uri.host?.takeIf { it.isNotBlank() }
                        ?: scheme
                    onExternalAppRequested(
                        PendingExternalAppIntent(
                            url = uri.toString(),
                            targetLabel = targetLabel,
                            intent = intent
                        )
                    )
                }
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                hadMainFrameError = false
                val safeUrl = url ?: return
                currentPageHost = runCatching { Uri.parse(safeUrl).host }.getOrNull()
                injectShieldScript(view, getSettings())
                onUrlChanged(
                    getTab().id,
                    safeUrl,
                    view?.canGoBack() ?: false,
                    view?.canGoForward() ?: false
                )
                onProgressChanged(getTab().id, 15, true)
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceErrorCompat
            ) {
                if (request.isForMainFrame) {
                    hadMainFrameError = true
                    val code = if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_RESOURCE_ERROR_GET_CODE)) {
                        error.errorCode
                    } else {
                        -1
                    }
                    onMainFrameError(getTab().id, code)
                }
            }

            override fun onReceivedHttpError(
                view: WebView,
                request: WebResourceRequest,
                errorResponse: WebResourceResponse
            ) {
                super.onReceivedHttpError(view, request, errorResponse)
                if (request.isForMainFrame && errorResponse.statusCode == 502) {
                    hadMainFrameError = true
                    onMainFrameError(getTab().id, 502)
                }
            }

            override fun onSafeBrowsingHit(
                view: WebView,
                request: WebResourceRequest,
                threatType: Int,
                callback: SafeBrowsingResponseCompat
            ) {
                val cfg = getSettings()
                if (!cfg.safeBrowsingEnabled) {
                    if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_RESPONSE_PROCEED)) {
                        callback.proceed(false)
                    }
                    return
                }
                val threatDesc = when (threatType) {
                    SAFE_BROWSING_THREAT_MALWARE -> "Malware detected"
                    SAFE_BROWSING_THREAT_PHISHING -> "Phishing / deceptive site detected"
                    SAFE_BROWSING_THREAT_UNWANTED_SOFTWARE -> "Harmful or unwanted software"
                    SAFE_BROWSING_THREAT_BILLING -> "Suspicious billing / fraud risk"
                    else -> "Potentially dangerous site"
                }
                val blockedUrl = request.url?.toString().orEmpty()
                onSafeBrowsingAlert(
                    PendingSafeBrowsingAlert(
                        tabId = getTab().id,
                        url = blockedUrl,
                        threatDescription = threatDesc,
                        onBackToSafety = {
                            if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_RESPONSE_BACK_TO_SAFETY)) {
                                callback.backToSafety(true)
                            }
                        },
                        onProceedUnsafe = {
                            if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_RESPONSE_PROCEED)) {
                                callback.proceed(false)
                            }
                        }
                    )
                )
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                injectShieldScript(view, getSettings())
                val current = getTab()
                val safeUrl = url ?: current.url
                ExtensionEngine.buildInjectionScript(getExtensions(), safeUrl)?.let { extScript ->
                    view?.evaluateJavascript(extScript, null)
                }
                val safeTitle = view?.title?.takeIf { it.isNotBlank() } ?: current.title
                onUrlChanged(
                    current.id,
                    safeUrl,
                    view?.canGoBack() ?: false,
                    view?.canGoForward() ?: false
                )
                if (!hadMainFrameError) {
                    onPageVisited(current.id, safeUrl, safeTitle, current.isIncognito)
                    onMainFrameSuccess(current.id)
                }
                onProgressChanged(current.id, 100, false)
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?
            ) {
                handler?.cancel()
                val reason = when (error?.primaryError) {
                    SslError.SSL_EXPIRED -> "expired"
                    SslError.SSL_IDMISMATCH -> "hostname mismatch"
                    SslError.SSL_UNTRUSTED -> "untrusted authority"
                    else -> "invalid certificate"
                }
                Toast.makeText(
                    context,
                    "Blocked unsafe HTTPS ($reason)",
                    Toast.LENGTH_LONG
                ).show()
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: android.webkit.RenderProcessGoneDetail?
            ): Boolean {
                if (view != null) {
                    poolManager.replaceCrashedWebView(getTab().id, view)
                }
                onRendererCrashed(getTab().id)
                return true
            }
        }

        webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val cfg = getSettings()
                if (cfg.blockPopups && !isUserGesture) {
                    onBlockedResource(getTab().id, BlockCategory.AD)
                    return false
                }
                val pageHost = runCatching { Uri.parse(view?.url ?: getTab().url).host }.getOrNull()
                val hitExtra = view?.hitTestResult?.extra
                if (cfg.blockPopups && cfg.adBlockEnabled && !hitExtra.isNullOrBlank()) {
                    val hitEval = AdBlockerEngine.evaluateRequest(
                        requestUrl = hitExtra,
                        pageHost = pageHost,
                        adBlockEnabled = true,
                        aggressiveMode = cfg.aggressiveAdBlock
                    )
                    if (hitEval.category != BlockCategory.NONE) {
                        onBlockedResource(getTab().id, hitEval.category)
                        return false
                    }
                }
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val hostContext = view?.context ?: context
                val tempWebView = WebView(hostContext).apply {
                    val tempRef = this
                    var handled = false
                    fun routePopupUrl(candidateUrl: String) {
                        if (handled) return
                        handled = true
                        if (candidateUrl.isNotBlank() && candidateUrl != "about:blank") {
                            val curCfg = getSettings()
                            val curHost = runCatching { Uri.parse(getTab().url).host }.getOrNull()
                            val eval = if (curCfg.blockPopups && curCfg.adBlockEnabled) {
                                AdBlockerEngine.evaluateRequest(
                                    requestUrl = candidateUrl,
                                    pageHost = curHost,
                                    adBlockEnabled = true,
                                    aggressiveMode = curCfg.aggressiveAdBlock
                                )
                            } else {
                                BlockCheckResult(BlockCategory.NONE)
                            }
                            if (eval.category != BlockCategory.NONE) {
                                onBlockedResource(getTab().id, eval.category)
                            } else {
                                val finalUrl = if (curCfg.stripTrackingParams) {
                                    val (clean, stripped) = AdBlockerEngine.stripTrackingParameters(candidateUrl)
                                    if (stripped > 0) onTrackingParamsStripped(getTab().id, stripped)
                                    clean
                                } else {
                                    candidateUrl
                                }
                                onOpenNewTabRequested(finalUrl)
                            }
                        }
                        tempRef.post {
                            tempRef.stopLoading()
                            tempRef.destroy()
                        }
                    }
                    webViewClient = object : WebViewClientCompat() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest
                        ): Boolean {
                            routePopupUrl(request.url?.toString().orEmpty())
                            return true
                        }

                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            val candidate = url.orEmpty()
                            if (candidate.isNotBlank() && candidate != "about:blank") {
                                view?.stopLoading()
                                routePopupUrl(candidate)
                            }
                        }
                    }
                    postDelayed({
                        if (!handled) {
                            handled = true
                            stopLoading()
                            destroy()
                        }
                    }, 5_000L)
                }
                transport.webView = tempWebView
                resultMsg.sendToTarget()
                return true
            }

            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                super.onProgressChanged(view, newProgress)
                onProgressChanged(getTab().id, newProgress, newProgress < 100)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                super.onReceivedTitle(view, title)
                if (!title.isNullOrBlank()) {
                    onTitleChanged(getTab().id, title)
                }
            }

            override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                super.onReceivedIcon(view, icon)
                poolManager.setFavicon(getTab().id, icon)
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                val origin = request.origin?.host?.takeIf { it.isNotBlank() }
                    ?: request.origin?.toString()
                    ?: return request.deny()

                val types = mutableListOf<SitePermissionType>()
                val allowedResources = mutableListOf<String>()
                request.resources.forEach { res ->
                    when (res) {
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> {
                            types.add(SitePermissionType.CAMERA)
                            allowedResources.add(res)
                        }
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> {
                            types.add(SitePermissionType.MICROPHONE)
                            allowedResources.add(res)
                        }
                    }
                }
                if (types.isEmpty()) {
                    request.deny()
                    return
                }

                onSitePermissionRequested(
                    origin,
                    types.distinct(),
                    {
                        runCatching { request.grant(allowedResources.toTypedArray()) }
                    },
                    {
                        runCatching { request.deny() }
                    }
                )
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                if (origin.isNullOrBlank() || callback == null) {
                    callback?.invoke(origin, false, false)
                    return
                }
                val host = runCatching { Uri.parse(origin).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: origin
                onSitePermissionRequested(
                    host,
                    listOf(SitePermissionType.LOCATION),
                    { callback.invoke(origin, true, false) },
                    { callback.invoke(origin, false, false) }
                )
            }

            override fun onJsAlert(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                onJsDialog(
                    JsDialogRequest.Alert(
                        message = message.orEmpty(),
                        onConfirm = { result?.confirm() },
                        onDismiss = { result?.cancel() }
                    )
                )
                return true
            }

            override fun onJsConfirm(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                onJsDialog(
                    JsDialogRequest.Confirm(
                        message = message.orEmpty(),
                        onConfirm = { result?.confirm() },
                        onDismiss = { result?.cancel() }
                    )
                )
                return true
            }

            override fun onJsPrompt(
                view: WebView?,
                url: String?,
                message: String?,
                defaultValue: String?,
                result: JsPromptResult?
            ): Boolean {
                onJsDialog(
                    JsDialogRequest.Prompt(
                        message = message.orEmpty(),
                        defaultValue = defaultValue.orEmpty(),
                        onConfirm = { value -> result?.confirm(value) },
                        onDismiss = { result?.cancel() }
                    )
                )
                return true
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                if (filePathCallback != null) {
                    onFileChooserRequested(filePathCallback)
                    return true
                }
                return false
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                super.onShowCustomView(view, callback)
                onFullscreenVideoChanged(view)
            }

            override fun onHideCustomView() {
                super.onHideCustomView()
                onFullscreenVideoChanged(null)
            }
        }
    }

    poolManager.register(tab.id, webView)

    val restored = tab.savedWebState?.let { bundle ->
        !bundle.isEmpty && webView.restoreState(bundle) != null
    } ?: false

    if (!restored && tab.url.isNotBlank()) {
        val (cleanUrl, stripped) = if (settings.stripTrackingParams) {
            AdBlockerEngine.stripTrackingParameters(tab.url)
        } else {
            tab.url to 0
        }
        if (stripped > 0) onTrackingParamsStripped(tab.id, stripped)
        webView.loadUrl(cleanUrl, privacyHeaders)
    }

    return webView
}

@SuppressLint("SetJavaScriptEnabled")
private fun configureCoreWebSettings(
    webView: WebView,
    tab: BrowserTab,
    settings: BrowserSettings
) {
    webView.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        databaseEnabled = !tab.isIncognito
        useWideViewPort = true
        loadWithOverviewMode = true
        builtInZoomControls = true
        displayZoomControls = false
        javaScriptCanOpenWindowsAutomatically = false
        setSupportMultipleWindows(true)
        loadsImagesAutomatically = true
        @Suppress("DEPRECATION")
        saveFormData = false
        setGeolocationEnabled(true)
        allowFileAccess = false
        @Suppress("DEPRECATION")
        allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        allowUniversalAccessFromFileURLs = false
        allowContentAccess = true
        mixedContentMode = if (settings.httpsUpgradeEnabled) {
            WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        } else {
            WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        }
        if (tab.isDesktopMode) {
            userAgentString = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        }
    }
}

private fun applyDynamicWebSettings(webView: WebView, tab: BrowserTab, settings: BrowserSettings) {
    val cookieManager = CookieManager.getInstance()
    if (settings.strictNoCookies) {
        cookieManager.setAcceptCookie(false)
        cookieManager.setAcceptThirdPartyCookies(webView, false)
    } else {
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(
            webView,
            !settings.blockThirdPartyCookies && !tab.isIncognito
        )
    }

    webView.settings.mediaPlaybackRequiresUserGesture = settings.blockAutoplay
    webView.settings.textZoom = settings.textZoomPercent.coerceIn(75, 175)
    webView.settings.cacheMode = if (tab.isIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT

    if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
        WebSettingsCompat.setSafeBrowsingEnabled(webView.settings, settings.safeBrowsingEnabled)
    }

    if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
        WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, settings.forceDarkWebContent)
    } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
        @Suppress("DEPRECATION")
        WebSettingsCompat.setForceDark(
            webView.settings,
            if (settings.forceDarkWebContent) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF
        )
    }

    if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
        val tagState = (webView.tag as? WebViewTagState) ?: WebViewTagState().also { webView.tag = it }
        var docStartHash = settings.adBlockEnabled.hashCode()
        docStartHash = 31 * docStartHash + settings.aggressiveAdBlock.hashCode()
        docStartHash = 31 * docStartHash + settings.blockPopups.hashCode()
        docStartHash = 31 * docStartHash + settings.blockCookieBanners.hashCode()
        docStartHash = 31 * docStartHash + settings.antiFingerprintEnabled.hashCode()
        docStartHash = 31 * docStartHash + settings.ecoGpuMode.hashCode()
        if (tagState.lastDocumentStartHash != docStartHash) {
            runCatching { tagState.documentStartScriptHandler?.remove() }
            tagState.documentStartScriptHandler = null
            tagState.lastDocumentStartHash = docStartHash
            if (settings.adBlockEnabled || settings.blockPopups || settings.blockCookieBanners || settings.antiFingerprintEnabled || settings.ecoGpuMode) {
                val script = AdBlockerEngine.buildDocumentStartScript(
                    adBlockEnabled = settings.adBlockEnabled,
                    aggressiveAdBlock = settings.aggressiveAdBlock,
                    blockPopups = settings.blockPopups,
                    blockCookieBanners = settings.blockCookieBanners,
                    antiFingerprintEnabled = settings.antiFingerprintEnabled,
                    ecoGpuMode = settings.ecoGpuMode
                )
                runCatching {
                    tagState.documentStartScriptHandler = WebViewCompat.addDocumentStartJavaScript(
                        webView,
                        script,
                        setOf("*")
                    )
                }
            }
        }
    }
}

private fun injectShieldScript(view: WebView?, settings: BrowserSettings) {
    if (view == null) return
    if (!settings.adBlockEnabled && !settings.blockCookieBanners && !settings.antiFingerprintEnabled && !settings.ecoGpuMode) {
        return
    }
    val script = AdBlockerEngine.buildCosmeticAndShieldScript(
        adBlockEnabled = settings.adBlockEnabled,
        blockCookieBanners = settings.blockCookieBanners,
        antiFingerprintEnabled = settings.antiFingerprintEnabled,
        ecoGpuMode = settings.ecoGpuMode,
        aggressiveAdBlock = settings.aggressiveAdBlock,
        allowReapply = true
    )
    view.evaluateJavascript(script, null)
}

fun extractReaderArticle(
    webView: WebView,
    currentUrl: String,
    onExtracted: (ReaderArticle?) -> Unit
) {
    val script = AdBlockerEngine.buildReaderExtractionScript()
    webView.evaluateJavascript(script) { raw ->
        val article = runCatching {
            if (raw.isNullOrBlank() || raw == "null") return@runCatching null
            val jsonStr = JSONTokener(raw).nextValue() as? String ?: return@runCatching null
            val obj = JSONObject(jsonStr)
            val arr = obj.optJSONArray("paragraphs")
            val paragraphs = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val p = arr.optString(i).trim()
                        if (p.isNotEmpty()) add(p)
                    }
                }
            }
            if (paragraphs.isEmpty()) return@runCatching null
            ReaderArticle(
                title = obj.optString("title").ifBlank { "Reader View" },
                byline = obj.optString("byline"),
                url = currentUrl,
                paragraphs = paragraphs
            )
        }.getOrNull()
        onExtracted(article)
    }
}

fun autofillCredentialsInWebView(webView: WebView, username: String, password: String) {
    val safeUser = JSONObject.quote(username)
    val safePass = JSONObject.quote(password)
    val js = """
        (function() {
          const passInputs = document.querySelectorAll('input[type="password"]');
          if (!passInputs.length) return false;
          const setNativeValue = (el, val) => {
            const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
            setter.call(el, val);
            el.dispatchEvent(new Event('input', { bubbles: true }));
            el.dispatchEvent(new Event('change', { bubbles: true }));
          };
          const passEl = passInputs[0];
          setNativeValue(passEl, $safePass);
          const form = passEl.form || document;
          const userInputs = form.querySelectorAll('input[type="email"], input[type="text"], input[name*="user" i], input[name*="login" i]');
          for (const u of userInputs) {
            if (u.offsetParent !== null) {
              setNativeValue(u, $safeUser);
              break;
            }
          }
          return true;
        })();
    """.trimIndent()
    webView.evaluateJavascript(js, null)
}
