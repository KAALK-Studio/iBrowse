package com.example.model

import android.os.Bundle
import java.util.UUID

enum class SearchEngine(
    val displayName: String,
    val searchUrlTemplate: String,
    val badge: String
) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s", "DDG"),
    STARTPAGE("Startpage", "https://www.startpage.com/sp/search?query=%s", "SP"),
    BRAVE("Brave Search", "https://search.brave.com/search?q=%s", "BRV"),
    GOOGLE("Google", "https://www.google.com/search?q=%s", "G")
}

enum class TunnelMode {
    DIRECT,
    SOCKS5,
    SSH_PROXY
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
    val host: String = "127.0.0.1",
    val port: Int = 1080,
    val username: String = "",
    val password: String = "",
    val bypassLocalAddresses: Boolean = true
) {
    val enabled: Boolean
        get() = tunnelMode != TunnelMode.DIRECT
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
    data class BridgeReady(val localPort: Int, val targetHost: String, val targetPort: Int) : ProxyStatus
    data class Connected(val targetHost: String, val targetPort: Int, val latencyMs: Long) : ProxyStatus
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
    val blockThirdPartyCookies: Boolean = true,
    val blockCookieBanners: Boolean = true,
    val strictNoCookies: Boolean = false,
    val httpsUpgradeEnabled: Boolean = true,
    val stripTrackingParams: Boolean = true,
    val antiFingerprintEnabled: Boolean = true,
    val saveHistoryEnabled: Boolean = true,
    val autoHibernateTabs: Boolean = true,
    val ecoGpuMode: Boolean = false,
    val forceDarkWebContent: Boolean = false,
    val searchEngine: SearchEngine = SearchEngine.DUCKDUCKGO,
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
    val isHibernated: Boolean = false,
    val savedWebState: Bundle? = null,
    val tabStats: PrivacyStats = PrivacyStats(),
    val lastActiveAt: Long = System.currentTimeMillis()
) {
    val isHome: Boolean
        get() = url.isBlank()
}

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
