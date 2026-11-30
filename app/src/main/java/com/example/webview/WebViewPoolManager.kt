package com.example.webview

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.model.MemorySnapshot

class WebViewPoolManager {

    private val activeWebViews = LinkedHashMap<String, WebView>()

    fun get(tabId: String): WebView? = activeWebViews[tabId]

    fun register(tabId: String, webView: WebView) {
        activeWebViews[tabId] = webView
    }

    fun activeCount(): Int = activeWebViews.size

    fun detachFromParent(webView: WebView) {
        (webView.parent as? ViewGroup)?.removeView(webView)
    }

    /**
     * Hibernates tabs other than [activeTabId] to eliminate background WebView renderer RAM/CPU/GPU usage.
     * Returns a map of tabId -> serialized Bundle state (max 256KB per tab).
     */
    fun hibernateInactiveTabs(
        activeTabId: String,
        maxActiveWebViews: Int = 1
    ): Map<String, Bundle?> {
        if (activeWebViews.size <= maxActiveWebViews) return emptyMap()
        val hibernatedStates = mutableMapOf<String, Bundle?>()
        val idsToHibernate = activeWebViews.keys
            .filter { it != activeTabId }
            .take((activeWebViews.size - maxActiveWebViews).coerceAtLeast(0))

        for (tabId in idsToHibernate) {
            val webView = activeWebViews.remove(tabId) ?: continue
            val savedBundle = Bundle()
            runCatching {
                if (WebViewFeature.isFeatureSupported(WebViewFeature.SAVE_STATE)) {
                    WebViewCompat.saveState(webView, savedBundle, 256 * 1024, true)
                } else {
                    webView.saveState(savedBundle)
                }
            }
            hibernatedStates[tabId] = if (savedBundle.isEmpty) null else savedBundle
            destroyWebViewSafely(webView)
        }
        return hibernatedStates
    }

    fun destroyTab(tabId: String) {
        val webView = activeWebViews.remove(tabId) ?: return
        destroyWebViewSafely(webView)
    }

    fun replaceCrashedWebView(tabId: String, crashedView: WebView) {
        if (activeWebViews[tabId] === crashedView) {
            activeWebViews.remove(tabId)
        }
        destroyWebViewSafely(crashedView)
    }

    fun trimMemoryAndCaches(clearDiskCache: Boolean = true) {
        activeWebViews.values.forEach { webView ->
            runCatching {
                webView.freeMemory()
                if (clearDiskCache) {
                    webView.clearCache(false)
                }
            }
        }
        System.gc()
    }

    fun wipeAllBrowsingData(context: Context) {
        val all = activeWebViews.values.toList()
        activeWebViews.clear()
        all.forEach { webView ->
            runCatching {
                webView.clearCache(true)
                webView.clearHistory()
                webView.clearFormData()
            }
            destroyWebViewSafely(webView)
        }
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeAllCookies(null)
            cookieManager.removeSessionCookies(null)
            cookieManager.flush()
        }
        runCatching {
            WebStorage.getInstance().deleteAllData()
        }
        runCatching {
            WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword()
        }
    }

    fun destroyAll() {
        val all = activeWebViews.values.toList()
        activeWebViews.clear()
        all.forEach { destroyWebViewSafely(it) }
    }

    fun memorySnapshot(hibernatedTabCount: Int): MemorySnapshot {
        val rt = Runtime.getRuntime()
        val usedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).coerceAtLeast(1L)
        val maxMb = (rt.maxMemory() / (1024L * 1024L)).coerceAtLeast(usedMb)
        return MemorySnapshot(
            usedAppRamMb = usedMb,
            maxAppRamMb = maxMb,
            activeWebViewCount = activeWebViews.size,
            hibernatedTabCount = hibernatedTabCount
        )
    }

    fun setForegroundPriority(tabId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activeWebViews[tabId]?.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        }
    }

    private fun destroyWebViewSafely(webView: WebView) {
        runCatching {
            webView.stopLoading()
            webView.onPause()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_WAIVED, true)
            }
            detachFromParent(webView)
            webView.removeAllViews()
            webView.destroy()
        }
    }
}
