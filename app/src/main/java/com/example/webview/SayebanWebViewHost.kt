package com.example.webview

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.example.model.BrowserSettings
import com.example.model.BrowserTab
import com.example.model.ContextMenuTarget
import com.example.model.JsDialogRequest
import com.example.privacy.AdBlockerEngine
import com.example.privacy.BlockCategory
import org.json.JSONObject

private class WebViewTagState(
    var lastNavigationToken: Long = -1L,
    var lastSettingsHash: Int = 0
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
    onPageVisited: (String, String, String) -> Unit,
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
    modifier: Modifier = Modifier
) {
    val currentTab by rememberUpdatedState(tab)
    val currentSettings by rememberUpdatedState(settings)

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
        settings.forceDarkWebContent
    ) {
        var h = settings.strictNoCookies.hashCode()
        h = 31 * h + settings.blockThirdPartyCookies.hashCode()
        h = 31 * h + settings.forceDarkWebContent.hashCode()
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
                onMainFrameSuccess = onMainFrameSuccess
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
                    applyDynamicWebSettings(existing, settings)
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
                    onMainFrameSuccess = onMainFrameSuccess
                )
            }

            if (container.childCount == 0 || container.getChildAt(0) !== webView) {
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
        }
    )

    DisposableEffect(tab.id) {
        poolManager.get(tab.id)?.let { wv ->
            wv.onResume()
            poolManager.setForegroundPriority(tab.id)
        }
        onDispose {
            poolManager.get(tab.id)?.onPause()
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
    onTitleChanged: (String, String) -> Unit,
    onUrlChanged: (String, String, Boolean, Boolean) -> Unit,
    onPageVisited: (String, String, String) -> Unit,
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
    onMainFrameSuccess: (String) -> Unit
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
        applyDynamicWebSettings(this, settings)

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
            triggerSystemDownload(context, url, userAgent, contentDisposition, mimeType)
        }

        webViewClient = object : WebViewClient() {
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
                    adBlockEnabled = true
                )
                if (result.category != BlockCategory.NONE) {
                    onBlockedResource(getTab().id, result.category)
                    return AdBlockerEngine.emptyBlockedResponse(reqUrl)
                }
                return null
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return false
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
                        view?.loadUrl(target, privacyHeaders)
                        return true
                    }
                    return false
                }
                runCatching {
                    val intent = if (scheme == "intent") {
                        Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
                    } else {
                        Intent(Intent.ACTION_VIEW, uri)
                    }
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                hadMainFrameError = false
                val safeUrl = url ?: return
                currentPageHost = runCatching { Uri.parse(safeUrl).host }.getOrNull()
                onUrlChanged(
                    getTab().id,
                    safeUrl,
                    view?.canGoBack() ?: false,
                    view?.canGoForward() ?: false
                )
                onProgressChanged(getTab().id, 15, true)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: android.webkit.WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    hadMainFrameError = true
                    onMainFrameError(getTab().id, error?.errorCode ?: -1)
                }
            }

            override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: WebResourceResponse?
            ) {
                super.onReceivedHttpError(view, request, errorResponse)
                if (request?.isForMainFrame == true && errorResponse?.statusCode == 502) {
                    hadMainFrameError = true
                    onMainFrameError(getTab().id, 502)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                injectShieldScript(view, getSettings())
                val safeUrl = url ?: getTab().url
                val safeTitle = view?.title?.takeIf { it.isNotBlank() } ?: getTab().title
                onUrlChanged(
                    getTab().id,
                    safeUrl,
                    view?.canGoBack() ?: false,
                    view?.canGoForward() ?: false
                )
                if (!hadMainFrameError) {
                    onPageVisited(getTab().id, safeUrl, safeTitle)
                    onMainFrameSuccess(getTab().id)
                }
                onProgressChanged(getTab().id, 100, false)
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?
            ) {
                handler?.cancel()
                Toast.makeText(
                    context,
                    "Invalid HTTPS certificate blocked",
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
        databaseEnabled = true
        useWideViewPort = true
        loadWithOverviewMode = true
        builtInZoomControls = true
        displayZoomControls = false
        javaScriptCanOpenWindowsAutomatically = false
        setSupportMultipleWindows(false)
        mediaPlaybackRequiresUserGesture = true
        loadsImagesAutomatically = true
        cacheMode = WebSettings.LOAD_DEFAULT
        @Suppress("DEPRECATION")
        saveFormData = false
        setGeolocationEnabled(false)
        allowFileAccess = false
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

private fun applyDynamicWebSettings(webView: WebView, settings: BrowserSettings) {
    val cookieManager = CookieManager.getInstance()
    if (settings.strictNoCookies) {
        cookieManager.setAcceptCookie(false)
        cookieManager.setAcceptThirdPartyCookies(webView, false)
    } else {
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, !settings.blockThirdPartyCookies)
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
        ecoGpuMode = settings.ecoGpuMode
    )
    view.evaluateJavascript(script, null)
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

fun triggerSystemDownload(
    context: Context,
    url: String,
    userAgent: String? = null,
    contentDisposition: String? = null,
    mimeType: String? = null
) {
    runCatching {
        val request = DownloadManager.Request(Uri.parse(url)).apply {
            if (!mimeType.isNullOrBlank()) setMimeType(mimeType)
            if (!userAgent.isNullOrBlank()) addRequestHeader("User-Agent", userAgent)
            val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
            setTitle(fileName)
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
        }
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.enqueue(request)
        Toast.makeText(context, "Downloading file…", Toast.LENGTH_SHORT).show()
    }.onFailure {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }
}
