package com.example.model

import android.content.Intent
import android.os.Bundle
import java.util.UUID

enum class SearchEngine(
    val displayName: String,
    val searchUrlTemplate: String,
    val badge: String
) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s", "DDG"),
    GOOGLE("Google", "https://www.google.com/search?q=%s", "G"),
    BING("Bing", "https://www.bing.com/search?q=%s", "BING"),
    YAHOO("Yahoo", "https://search.yahoo.com/search?p=%s", "Y!"),
    YANDEX("Yandex", "https://yandex.com/search/?text=%s", "YA"),
    BRAVE("Brave Search", "https://search.brave.com/search?q=%s", "BRV"),
    STARTPAGE("Startpage", "https://www.startpage.com/sp/search?query=%s", "SP"),
    ECOSIA("Ecosia", "https://www.ecosia.org/search?q=%s", "ECO"),
    QWANT("Qwant", "https://www.qwant.com/?q=%s", "QW")
}

enum class TunnelMode(
    val displayName: String,
    val defaultPort: Int
) {
    DIRECT("Direct", 0),
    HTTP("HTTP", 8080),
    HTTPS("HTTPS", 443),
    FTP("FTP", 2121),
    SOCKS5("SOCKS5", 1080),
    SSH_PROXY("SSH SOCKS5", 22),
    V2RAY("V2Ray", 10808);

    val isProxyEnabled: Boolean
        get() = this != DIRECT
}

enum class ProxyPreset(
    val label: String,
    val host: String,
    val port: Int
) {
    DEFAULT_LOCAL("Local (1080)", "127.0.0.1", 1080),
    TOR_ORBOT("Tor / Orbot (9050)", "127.0.0.1", 9050),
    XRAY_V2RAY("V2Ray / Xray (10808)", "127.0.0.1", 10808),
    CUSTOM("Custom", "127.0.0.1", 1080)
}

data class ProxyConfig(
    val tunnelMode: TunnelMode = TunnelMode.SOCKS5,
    val lastProxyMode: TunnelMode = TunnelMode.SOCKS5,
    val host: String = "127.0.0.1",
    val port: Int = 1080,
    val username: String = "",
    val password: String = "",
    val bypassLocalAddresses: Boolean = true,
    val v2rayCorePort: Int = 10808,
    val v2rayUseHttpCore: Boolean = false,
    val v2rayUseExternalCore: Boolean = false,
    val v2rayShareUri: String = ""
) {
    val enabled: Boolean
        get() = tunnelMode != TunnelMode.DIRECT

    val effectiveResumeMode: TunnelMode
        get() = if (lastProxyMode != TunnelMode.DIRECT) lastProxyMode else TunnelMode.SOCKS5
}

data class SshConfig(
    val host: String = "",
    val port: Int = 22,
    val username: String = "",
    val password: String = "",
    val privateKeyPem: String = "",
    val jumpEnabled: Boolean = false,
    val jumpHost: String = "",
    val jumpPort: Int = 22,
    val jumpUsername: String = "",
    val jumpPassword: String = "",
    val jumpPrivateKeyPem: String = ""
)

sealed interface ProxyStatus {
    data object Direct : ProxyStatus
    data class BridgeReady(val localPort: Int, val targetHost: String, val targetPort: Int, val modeLabel: String = "Proxy") : ProxyStatus
    data class Connected(val targetHost: String, val targetPort: Int, val latencyMs: Long, val modeLabel: String = "Proxy") : ProxyStatus
    data class Unreachable(val targetHost: String, val targetPort: Int, val reason: String) : ProxyStatus
    data class SshConnecting(val host: String, val viaJump: Boolean) : ProxyStatus
    data class SshConnected(
        val host: String,
        val port: Int,
        val jumpHost: String?,
        val localSocksPort: Int
    ) : ProxyStatus
    data class Error(val message: String) : ProxyStatus
}

data class BrowserExtension(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val matchPattern: String = "*",
    val cssCode: String = "",
    val jsCode: String = "",
    val enabled: Boolean = false,
    val isBuiltIn: Boolean = false
)

data class PrivacyStats(
    val adsBlocked: Int = 0,
    val trackersBlocked: Int = 0,
    val cookieBannersHidden: Int = 0,
    val trackingParamsStripped: Int = 0
) {
    val totalBlocked: Int
        get() = adsBlocked + trackersBlocked + trackingParamsStripped
}

data class BrowserSettings(
    val adBlockEnabled: Boolean = true,
    val aggressiveAdBlock: Boolean = true,
    val blockPopups: Boolean = true,
    val blockThirdPartyCookies: Boolean = true,
    val blockCookieBanners: Boolean = true,
    val strictNoCookies: Boolean = false,
    val httpsUpgradeEnabled: Boolean = true,
    val stripTrackingParams: Boolean = true,
    val antiFingerprintEnabled: Boolean = true,
    val safeBrowsingEnabled: Boolean = true,
    val blockAutoplay: Boolean = true,
    val saveHistoryEnabled: Boolean = true,
    val autoHibernateTabs: Boolean = true,
    val ecoGpuMode: Boolean = false,
    val forceDarkWebContent: Boolean = false,
    val textZoomPercent: Int = 100,
    val searchEngine: SearchEngine = SearchEngine.DUCKDUCKGO,
    val restoreTabsOnLaunch: Boolean = true,
    val homeGreetingText: String = "Welcome back",
    val homeWallpaperPath: String = "",
    val homeWallpaperDim: Boolean = true,
    val proxyConfig: ProxyConfig = ProxyConfig(),
    val sshConfig: SshConfig = SshConfig()
)

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Tab",
    val url: String = "",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = false,
    val isIncognito: Boolean = false,
    val isHibernated: Boolean = false,
    val isPwaStandalone: Boolean = false,
    val savedWebState: Bundle? = null,
    val tabStats: PrivacyStats = PrivacyStats(),
    val lastActiveAt: Long = System.currentTimeMillis()
) {
    val isHome: Boolean
        get() = url.isBlank()
}

data class ClosedTabEntry(
    val title: String,
    val url: String,
    val isDesktopMode: Boolean = false,
    val closedAt: Long = System.currentTimeMillis()
)

data class PersistedTabEntry(
    val id: String,
    val title: String,
    val url: String,
    val isDesktopMode: Boolean = false,
    val isPwaStandalone: Boolean = false,
    val lastActiveAt: Long = System.currentTimeMillis()
)

data class SavedTabSession(
    val tabs: List<PersistedTabEntry> = emptyList(),
    val activeTabId: String = ""
)

data class HomeFavoriteSite(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val colorIndex: Int = 0
)

enum class HomeWidgetType(
    val defaultTitle: String,
    val description: String,
    val defaultSpanFullWidth: Boolean
) {
    GREETING("Greeting", "Personal welcome message & date", true),
    CLOCK("Clock", "Analog & digital live timepiece", false),
    WEATHER("Weather", "Live & offline-cached forecast", false),
    MEMORY_RAM("RAM Monitor", "App & system memory gauge", false),
    BATTERY_CPU("Battery & CPU", "Power level, temp & CPU load", false),
    MARKET_CHART("Markets & Forex", "Live & offline stocks, crypto & FX charts", true),
    PHOTO_FRAME("Photo Frame", "Random downloaded internet photo (offline cached)", true)
}

data class HomeWidgetItem(
    val id: String = UUID.randomUUID().toString(),
    val type: HomeWidgetType,
    val title: String = type.defaultTitle,
    val enabled: Boolean = true,
    val installedOffline: Boolean = true,
    val spanFullWidth: Boolean = type.defaultSpanFullWidth,
    val order: Int = 0,
    val configJson: String = "{}"
)

data class BookmarkItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String
)

data class HistoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis()
)

data class SavedCredential(
    val id: String = UUID.randomUUID().toString(),
    val domain: String,
    val username: String,
    val password: String,
    val updatedAt: Long = System.currentTimeMillis()
)

enum class SitePermissionType(val label: String) {
    CAMERA("Camera"),
    MICROPHONE("Microphone"),
    LOCATION("Location")
}

data class SitePermissionEntry(
    val origin: String,
    val permissions: Map<SitePermissionType, Boolean> = emptyMap(),
    val updatedAt: Long = System.currentTimeMillis()
)

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELED
}

data class DownloadItem(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val fileName: String,
    val mimeType: String,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val errorMessage: String? = null,
    val isSuspicious: Boolean = false,
    val suspiciousReason: String? = null,
    val localUriString: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class PendingSafeBrowsingAlert(
    val tabId: String,
    val url: String,
    val threatDescription: String,
    val onBackToSafety: () -> Unit,
    val onProceedUnsafe: () -> Unit
)

data class PendingSitePermissionRequest(
    val origin: String,
    val requestedTypes: List<SitePermissionType>,
    val onGrant: () -> Unit,
    val onDeny: () -> Unit
)

data class PendingExternalAppIntent(
    val url: String,
    val targetLabel: String,
    val intent: Intent
)

data class PendingDownloadPrompt(
    val url: String,
    val fileName: String,
    val mimeType: String,
    val userAgent: String?,
    val isSuspicious: Boolean,
    val warningReason: String?
)

data class ReaderArticle(
    val title: String,
    val byline: String,
    val url: String,
    val paragraphs: List<String>
)

data class WebViewEngineInfo(
    val packageName: String = "Android System WebView",
    val versionName: String = "Unknown",
    val safeBrowsingSupported: Boolean = false,
    val siteIsolationSupported: Boolean = false
)

data class ContextMenuTarget(
    val linkUrl: String? = null,
    val imageUrl: String? = null,
    val title: String? = null
)

data class MemorySnapshot(
    val usedAppRamMb: Long = 0L,
    val maxAppRamMb: Long = 0L,
    val activeWebViewCount: Int = 0,
    val hibernatedTabCount: Int = 0
)

sealed interface JsDialogRequest {
    val message: String
    val onDismiss: () -> Unit

    data class Alert(
        override val message: String,
        val onConfirm: () -> Unit,
        override val onDismiss: () -> Unit
    ) : JsDialogRequest

    data class Confirm(
        override val message: String,
        val onConfirm: () -> Unit,
        override val onDismiss: () -> Unit
    ) : JsDialogRequest

    data class Prompt(
        override val message: String,
        val defaultValue: String,
        val onConfirm: (String) -> Unit,
        override val onDismiss: () -> Unit
    ) : JsDialogRequest
}

enum class ControlDestination {
    SETTINGS_HOME,
    SETTINGS_NETWORK,
    SETTINGS_PRIVACY,
    SETTINGS_APPEARANCE,
    SETTINGS_PERFORMANCE,
    SETTINGS_PERMISSIONS,
    LIBRARY_HISTORY,
    LIBRARY_BOOKMARKS,
    LIBRARY_DOWNLOADS,
    LIBRARY_PASSWORDS,
    LIBRARY_EXTENSIONS
}
