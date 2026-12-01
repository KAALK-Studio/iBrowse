package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BookmarkItem
import com.example.model.BrowserExtension
import com.example.model.BrowserSettings
import com.example.model.HistoryEntry
import com.example.model.HomeFavoriteSite
import com.example.model.HomeWidgetItem
import com.example.model.HomeWidgetType
import com.example.model.PersistedTabEntry
import com.example.model.ProxyConfig
import com.example.model.SavedCredential
import com.example.model.SavedTabSession
import com.example.model.SearchEngine
import com.example.model.SitePermissionEntry
import com.example.model.SitePermissionType
import com.example.model.SshConfig
import com.example.model.TunnelMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore by preferencesDataStore(name = "ibrowse_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val AD_BLOCK = booleanPreferencesKey("ad_block_enabled")
        val AGGRESSIVE_AD_BLOCK = booleanPreferencesKey("aggressive_ad_block")
        val BLOCK_POPUPS = booleanPreferencesKey("block_popups")
        val BLOCK_THIRD_PARTY_COOKIES = booleanPreferencesKey("block_third_party_cookies")
        val BLOCK_COOKIE_BANNERS = booleanPreferencesKey("block_cookie_banners")
        val STRICT_NO_COOKIES = booleanPreferencesKey("strict_no_cookies")
        val HTTPS_UPGRADE = booleanPreferencesKey("https_upgrade")
        val STRIP_TRACKING_PARAMS = booleanPreferencesKey("strip_tracking_params")
        val ANTI_FINGERPRINT = booleanPreferencesKey("anti_fingerprint")
        val SAFE_BROWSING = booleanPreferencesKey("safe_browsing")
        val BLOCK_AUTOPLAY = booleanPreferencesKey("block_autoplay")
        val SAVE_HISTORY = booleanPreferencesKey("save_history")
        val AUTO_HIBERNATE = booleanPreferencesKey("auto_hibernate")
        val ECO_GPU = booleanPreferencesKey("eco_gpu")
        val FORCE_DARK_WEB = booleanPreferencesKey("force_dark_web")
        val TEXT_ZOOM_PERCENT = intPreferencesKey("text_zoom_percent")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val RESTORE_TABS_ON_LAUNCH = booleanPreferencesKey("restore_tabs_on_launch")
        val HOME_GREETING_TEXT = stringPreferencesKey("home_greeting_text")
        val HOME_WALLPAPER_PATH = stringPreferencesKey("home_wallpaper_path")
        val HOME_WALLPAPER_DIM = booleanPreferencesKey("home_wallpaper_dim")

        val TUNNEL_MODE = stringPreferencesKey("tunnel_mode")
        val LAST_PROXY_MODE = stringPreferencesKey("last_proxy_mode")
        val PROXY_HOST = stringPreferencesKey("socks5_host")
        val PROXY_PORT = intPreferencesKey("socks5_port")
        val PROXY_USER = stringPreferencesKey("socks5_user")
        val PROXY_PASS = stringPreferencesKey("socks5_pass")
        val PROXY_BYPASS_LOCAL = booleanPreferencesKey("socks5_bypass_local")
        val V2RAY_CORE_PORT = intPreferencesKey("v2ray_core_port")
        val V2RAY_HTTP_CORE = booleanPreferencesKey("v2ray_http_core")
        val V2RAY_EXTERNAL_CORE = booleanPreferencesKey("v2ray_external_core")
        val V2RAY_SHARE_URI = stringPreferencesKey("v2ray_share_uri")

        val SSH_HOST = stringPreferencesKey("ssh_host")
        val SSH_PORT = intPreferencesKey("ssh_port")
        val SSH_USER = stringPreferencesKey("ssh_user")
        val SSH_PASS_ENC = stringPreferencesKey("ssh_pass_enc")
        val SSH_KEY_ENC = stringPreferencesKey("ssh_key_enc")
        val SSH_JUMP_ENABLED = booleanPreferencesKey("ssh_jump_enabled")
        val SSH_JUMP_HOST = stringPreferencesKey("ssh_jump_host")
        val SSH_JUMP_PORT = intPreferencesKey("ssh_jump_port")
        val SSH_JUMP_USER = stringPreferencesKey("ssh_jump_user")
        val SSH_JUMP_PASS_ENC = stringPreferencesKey("ssh_jump_pass_enc")
        val SSH_JUMP_KEY_ENC = stringPreferencesKey("ssh_jump_key_enc")

        val BOOKMARKS_JSON = stringPreferencesKey("bookmarks_json")
        val HISTORY_JSON = stringPreferencesKey("history_json")
        val SITE_PERMISSIONS_JSON = stringPreferencesKey("site_permissions_json")
        val EXTENSIONS_JSON = stringPreferencesKey("extensions_json")
        val HOME_FAVORITES_JSON = stringPreferencesKey("home_favorites_json")
        val HOME_WIDGETS_JSON = stringPreferencesKey("home_widgets_json")
        val OPEN_TABS_SESSION_JSON = stringPreferencesKey("open_tabs_session_json")
        val VAULT_ENC = stringPreferencesKey("vault_enc")
    }

    val settingsFlow: Flow<BrowserSettings> = context.dataStore.data.map { prefs ->
        decodeSettings(prefs)
    }

    val bookmarksFlow: Flow<List<BookmarkItem>> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.BOOKMARKS_JSON]
        if (raw.isNullOrBlank()) defaultBookmarks() else parseBookmarks(raw)
    }

    val historyFlow: Flow<List<HistoryEntry>> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.HISTORY_JSON]
        if (raw.isNullOrBlank()) emptyList() else parseHistory(raw)
    }

    val credentialsFlow: Flow<List<SavedCredential>> = context.dataStore.data.map { prefs ->
        val enc = prefs[Keys.VAULT_ENC]
        if (enc.isNullOrBlank()) emptyList() else parseCredentials(CredentialVaultCrypto.decrypt(enc))
    }

    val sitePermissionsFlow: Flow<List<SitePermissionEntry>> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.SITE_PERMISSIONS_JSON]
        if (raw.isNullOrBlank()) emptyList() else parseSitePermissions(raw)
    }

    val extensionsFlow: Flow<List<BrowserExtension>> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.EXTENSIONS_JSON]
        if (raw.isNullOrBlank()) defaultExtensions() else parseExtensions(raw)
    }

    val homeFavoritesFlow: Flow<List<HomeFavoriteSite>> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.HOME_FAVORITES_JSON]
        if (raw.isNullOrBlank()) defaultHomeFavorites() else parseHomeFavorites(raw)
    }

    val homeWidgetsFlow: Flow<List<HomeWidgetItem>> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.HOME_WIDGETS_JSON]
        if (raw.isNullOrBlank()) defaultHomeWidgets() else parseHomeWidgets(raw)
    }

    suspend fun readInitialTabSession(): SavedTabSession {
        val prefs = context.dataStore.data.first()
        val raw = prefs[Keys.OPEN_TABS_SESSION_JSON]
        if (raw.isNullOrBlank()) return SavedTabSession()
        return parseSavedTabSession(raw)
    }

    suspend fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
        context.dataStore.edit { prefs ->
            val current = decodeSettings(prefs)
            val updated = transform(current)

            prefs[Keys.AD_BLOCK] = updated.adBlockEnabled
            prefs[Keys.AGGRESSIVE_AD_BLOCK] = updated.aggressiveAdBlock
            prefs[Keys.BLOCK_POPUPS] = updated.blockPopups
            prefs[Keys.BLOCK_THIRD_PARTY_COOKIES] = updated.blockThirdPartyCookies
            prefs[Keys.BLOCK_COOKIE_BANNERS] = updated.blockCookieBanners
            prefs[Keys.STRICT_NO_COOKIES] = updated.strictNoCookies
            prefs[Keys.HTTPS_UPGRADE] = updated.httpsUpgradeEnabled
            prefs[Keys.STRIP_TRACKING_PARAMS] = updated.stripTrackingParams
            prefs[Keys.ANTI_FINGERPRINT] = updated.antiFingerprintEnabled
            prefs[Keys.SAFE_BROWSING] = updated.safeBrowsingEnabled
            prefs[Keys.BLOCK_AUTOPLAY] = updated.blockAutoplay
            prefs[Keys.SAVE_HISTORY] = updated.saveHistoryEnabled
            prefs[Keys.AUTO_HIBERNATE] = updated.autoHibernateTabs
            prefs[Keys.ECO_GPU] = updated.ecoGpuMode
            prefs[Keys.FORCE_DARK_WEB] = updated.forceDarkWebContent
            prefs[Keys.TEXT_ZOOM_PERCENT] = updated.textZoomPercent.coerceIn(75, 175)
            prefs[Keys.SEARCH_ENGINE] = updated.searchEngine.name
            prefs[Keys.RESTORE_TABS_ON_LAUNCH] = updated.restoreTabsOnLaunch
            prefs[Keys.HOME_GREETING_TEXT] = updated.homeGreetingText
            prefs[Keys.HOME_WALLPAPER_PATH] = updated.homeWallpaperPath
            prefs[Keys.HOME_WALLPAPER_DIM] = updated.homeWallpaperDim

            val resolvedLastProxy = if (updated.proxyConfig.tunnelMode != TunnelMode.DIRECT) {
                updated.proxyConfig.tunnelMode
            } else {
                updated.proxyConfig.effectiveResumeMode
            }
            prefs[Keys.TUNNEL_MODE] = updated.proxyConfig.tunnelMode.name
            prefs[Keys.LAST_PROXY_MODE] = resolvedLastProxy.name
            prefs[Keys.PROXY_HOST] = updated.proxyConfig.host
            prefs[Keys.PROXY_PORT] = updated.proxyConfig.port
            prefs[Keys.PROXY_USER] = updated.proxyConfig.username
            prefs[Keys.PROXY_PASS] = updated.proxyConfig.password
            prefs[Keys.PROXY_BYPASS_LOCAL] = updated.proxyConfig.bypassLocalAddresses
            prefs[Keys.V2RAY_CORE_PORT] = updated.proxyConfig.v2rayCorePort
            prefs[Keys.V2RAY_HTTP_CORE] = updated.proxyConfig.v2rayUseHttpCore
            prefs[Keys.V2RAY_EXTERNAL_CORE] = updated.proxyConfig.v2rayUseExternalCore
            prefs[Keys.V2RAY_SHARE_URI] = updated.proxyConfig.v2rayShareUri

            prefs[Keys.SSH_HOST] = updated.sshConfig.host
            prefs[Keys.SSH_PORT] = updated.sshConfig.port
            prefs[Keys.SSH_USER] = updated.sshConfig.username
            prefs[Keys.SSH_PASS_ENC] = CredentialVaultCrypto.encrypt(updated.sshConfig.password)
            prefs[Keys.SSH_KEY_ENC] = CredentialVaultCrypto.encrypt(updated.sshConfig.privateKeyPem)
            prefs[Keys.SSH_JUMP_ENABLED] = updated.sshConfig.jumpEnabled
            prefs[Keys.SSH_JUMP_HOST] = updated.sshConfig.jumpHost
            prefs[Keys.SSH_JUMP_PORT] = updated.sshConfig.jumpPort
            prefs[Keys.SSH_JUMP_USER] = updated.sshConfig.jumpUsername
            prefs[Keys.SSH_JUMP_PASS_ENC] = CredentialVaultCrypto.encrypt(updated.sshConfig.jumpPassword)
            prefs[Keys.SSH_JUMP_KEY_ENC] = CredentialVaultCrypto.encrypt(updated.sshConfig.jumpPrivateKeyPem)
        }
    }

    suspend fun saveBookmarks(items: List<BookmarkItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("url", item.url)
                }
            )
        }
        context.dataStore.edit { prefs -> prefs[Keys.BOOKMARKS_JSON] = arr.toString() }
    }

    suspend fun saveHistory(entries: List<HistoryEntry>) {
        val arr = JSONArray()
        entries.take(500).forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("title", entry.title)
                    put("url", entry.url)
                    put("visitedAt", entry.visitedAt)
                }
            )
        }
        context.dataStore.edit { prefs -> prefs[Keys.HISTORY_JSON] = arr.toString() }
    }

    suspend fun clearHistory() {
        context.dataStore.edit { prefs -> prefs.remove(Keys.HISTORY_JSON) }
    }

    suspend fun saveCredentials(items: List<SavedCredential>) {
        val arr = JSONArray()
        items.forEach { cred ->
            arr.put(
                JSONObject().apply {
                    put("id", cred.id)
                    put("domain", cred.domain)
                    put("username", cred.username)
                    put("password", cred.password)
                    put("updatedAt", cred.updatedAt)
                }
            )
        }
        val encrypted = CredentialVaultCrypto.encrypt(arr.toString())
        context.dataStore.edit { prefs -> prefs[Keys.VAULT_ENC] = encrypted }
    }

    suspend fun clearCredentials() {
        context.dataStore.edit { prefs -> prefs.remove(Keys.VAULT_ENC) }
    }

    suspend fun saveSitePermissions(items: List<SitePermissionEntry>) {
        val arr = JSONArray()
        items.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("origin", entry.origin)
                    put("updatedAt", entry.updatedAt)
                    val permsObj = JSONObject()
                    entry.permissions.forEach { (type, granted) ->
                        permsObj.put(type.name, granted)
                    }
                    put("permissions", permsObj)
                }
            )
        }
        context.dataStore.edit { prefs -> prefs[Keys.SITE_PERMISSIONS_JSON] = arr.toString() }
    }

    suspend fun saveExtensions(items: List<BrowserExtension>) {
        val arr = JSONArray()
        items.forEach { ext ->
            arr.put(
                JSONObject().apply {
                    put("id", ext.id)
                    put("name", ext.name)
                    put("description", ext.description)
                    put("matchPattern", ext.matchPattern)
                    put("cssCode", ext.cssCode)
                    put("jsCode", ext.jsCode)
                    put("enabled", ext.enabled)
                    put("isBuiltIn", ext.isBuiltIn)
                }
            )
        }
        context.dataStore.edit { prefs -> prefs[Keys.EXTENSIONS_JSON] = arr.toString() }
    }

    suspend fun saveHomeFavorites(items: List<HomeFavoriteSite>) {
        val arr = JSONArray()
        items.forEach { fav ->
            arr.put(
                JSONObject().apply {
                    put("id", fav.id)
                    put("title", fav.title)
                    put("url", fav.url)
                    put("colorIndex", fav.colorIndex)
                }
            )
        }
        context.dataStore.edit { prefs -> prefs[Keys.HOME_FAVORITES_JSON] = arr.toString() }
    }

    suspend fun saveHomeWidgets(items: List<HomeWidgetItem>) {
        val arr = JSONArray()
        items.sortedBy { it.order }.forEachIndexed { idx, w ->
            arr.put(
                JSONObject().apply {
                    put("id", w.id)
                    put("type", w.type.name)
                    put("title", w.title)
                    put("enabled", w.enabled)
                    put("installedOffline", w.installedOffline)
                    put("spanFullWidth", w.spanFullWidth)
                    put("order", idx)
                    put("configJson", w.configJson)
                }
            )
        }
        context.dataStore.edit { prefs -> prefs[Keys.HOME_WIDGETS_JSON] = arr.toString() }
    }

    suspend fun saveOpenTabsSession(session: SavedTabSession) {
        val obj = JSONObject().apply {
            put("activeTabId", session.activeTabId)
            val arr = JSONArray()
            session.tabs.forEach { tab ->
                arr.put(
                    JSONObject().apply {
                        put("id", tab.id)
                        put("title", tab.title)
                        put("url", tab.url)
                        put("isDesktopMode", tab.isDesktopMode)
                        put("isPwaStandalone", tab.isPwaStandalone)
                        put("lastActiveAt", tab.lastActiveAt)
                    }
                )
            }
            put("tabs", arr)
        }
        context.dataStore.edit { prefs -> prefs[Keys.OPEN_TABS_SESSION_JSON] = obj.toString() }
    }

    suspend fun clearOpenTabsSession() {
        context.dataStore.edit { prefs -> prefs.remove(Keys.OPEN_TABS_SESSION_JSON) }
    }

    private fun decodeSettings(prefs: Preferences): BrowserSettings {
        val engineName = prefs[Keys.SEARCH_ENGINE] ?: SearchEngine.DUCKDUCKGO.name
        val searchEngine = SearchEngine.entries.firstOrNull { it.name == engineName } ?: SearchEngine.DUCKDUCKGO

        val modeName = prefs[Keys.TUNNEL_MODE] ?: TunnelMode.SOCKS5.name
        val tunnelMode = TunnelMode.entries.firstOrNull { it.name == modeName } ?: TunnelMode.SOCKS5

        val lastProxyName = prefs[Keys.LAST_PROXY_MODE] ?: TunnelMode.SOCKS5.name
        val lastProxyMode = TunnelMode.entries.firstOrNull {
            it.name == lastProxyName && it != TunnelMode.DIRECT
        } ?: TunnelMode.SOCKS5

        return BrowserSettings(
            adBlockEnabled = prefs[Keys.AD_BLOCK] ?: true,
            aggressiveAdBlock = prefs[Keys.AGGRESSIVE_AD_BLOCK] ?: true,
            blockPopups = prefs[Keys.BLOCK_POPUPS] ?: true,
            blockThirdPartyCookies = prefs[Keys.BLOCK_THIRD_PARTY_COOKIES] ?: true,
            blockCookieBanners = prefs[Keys.BLOCK_COOKIE_BANNERS] ?: true,
            strictNoCookies = prefs[Keys.STRICT_NO_COOKIES] ?: false,
            httpsUpgradeEnabled = prefs[Keys.HTTPS_UPGRADE] ?: true,
            stripTrackingParams = prefs[Keys.STRIP_TRACKING_PARAMS] ?: true,
            antiFingerprintEnabled = prefs[Keys.ANTI_FINGERPRINT] ?: true,
            safeBrowsingEnabled = prefs[Keys.SAFE_BROWSING] ?: true,
            blockAutoplay = prefs[Keys.BLOCK_AUTOPLAY] ?: true,
            saveHistoryEnabled = prefs[Keys.SAVE_HISTORY] ?: true,
            autoHibernateTabs = prefs[Keys.AUTO_HIBERNATE] ?: true,
            ecoGpuMode = prefs[Keys.ECO_GPU] ?: false,
            forceDarkWebContent = prefs[Keys.FORCE_DARK_WEB] ?: false,
            textZoomPercent = (prefs[Keys.TEXT_ZOOM_PERCENT] ?: 100).coerceIn(75, 175),
            searchEngine = searchEngine,
            restoreTabsOnLaunch = prefs[Keys.RESTORE_TABS_ON_LAUNCH] ?: true,
            homeGreetingText = prefs[Keys.HOME_GREETING_TEXT] ?: "Welcome back",
            homeWallpaperPath = prefs[Keys.HOME_WALLPAPER_PATH] ?: "",
            homeWallpaperDim = prefs[Keys.HOME_WALLPAPER_DIM] ?: true,
            proxyConfig = ProxyConfig(
                tunnelMode = tunnelMode,
                lastProxyMode = lastProxyMode,
                host = prefs[Keys.PROXY_HOST] ?: "127.0.0.1",
                port = prefs[Keys.PROXY_PORT] ?: 1080,
                username = prefs[Keys.PROXY_USER] ?: "",
                password = prefs[Keys.PROXY_PASS] ?: "",
                bypassLocalAddresses = prefs[Keys.PROXY_BYPASS_LOCAL] ?: true,
                v2rayCorePort = prefs[Keys.V2RAY_CORE_PORT] ?: 10808,
                v2rayUseHttpCore = prefs[Keys.V2RAY_HTTP_CORE] ?: false,
                v2rayUseExternalCore = prefs[Keys.V2RAY_EXTERNAL_CORE] ?: false,
                v2rayShareUri = prefs[Keys.V2RAY_SHARE_URI] ?: ""
            ),
            sshConfig = SshConfig(
                host = prefs[Keys.SSH_HOST] ?: "",
                port = prefs[Keys.SSH_PORT] ?: 22,
                username = prefs[Keys.SSH_USER] ?: "",
                password = CredentialVaultCrypto.decrypt(prefs[Keys.SSH_PASS_ENC] ?: ""),
                privateKeyPem = CredentialVaultCrypto.decrypt(prefs[Keys.SSH_KEY_ENC] ?: ""),
                jumpEnabled = prefs[Keys.SSH_JUMP_ENABLED] ?: false,
                jumpHost = prefs[Keys.SSH_JUMP_HOST] ?: "",
                jumpPort = prefs[Keys.SSH_JUMP_PORT] ?: 22,
                jumpUsername = prefs[Keys.SSH_JUMP_USER] ?: "",
                jumpPassword = CredentialVaultCrypto.decrypt(prefs[Keys.SSH_JUMP_PASS_ENC] ?: ""),
                jumpPrivateKeyPem = CredentialVaultCrypto.decrypt(prefs[Keys.SSH_JUMP_KEY_ENC] ?: "")
            )
        )
    }

    private fun parseBookmarks(raw: String): List<BookmarkItem> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        BookmarkItem(
                            id = obj.optString("id"),
                            title = obj.optString("title"),
                            url = obj.optString("url")
                        )
                    )
                }
            }
        }.getOrElse { defaultBookmarks() }
    }

    private fun parseHistory(raw: String): List<HistoryEntry> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        HistoryEntry(
                            id = obj.optString("id"),
                            title = obj.optString("title"),
                            url = obj.optString("url"),
                            visitedAt = obj.optLong("visitedAt")
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun parseCredentials(raw: String): List<SavedCredential> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        SavedCredential(
                            id = obj.optString("id"),
                            domain = obj.optString("domain"),
                            username = obj.optString("username"),
                            password = obj.optString("password"),
                            updatedAt = obj.optLong("updatedAt")
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun parseSitePermissions(raw: String): List<SitePermissionEntry> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val permsObj = obj.optJSONObject("permissions") ?: JSONObject()
                    val map = mutableMapOf<SitePermissionType, Boolean>()
                    SitePermissionType.entries.forEach { type ->
                        if (permsObj.has(type.name)) {
                            map[type] = permsObj.optBoolean(type.name)
                        }
                    }
                    add(
                        SitePermissionEntry(
                            origin = obj.optString("origin"),
                            permissions = map,
                            updatedAt = obj.optLong("updatedAt")
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun parseExtensions(raw: String): List<BrowserExtension> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        BrowserExtension(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            description = obj.optString("description"),
                            matchPattern = obj.optString("matchPattern", "*"),
                            cssCode = obj.optString("cssCode"),
                            jsCode = obj.optString("jsCode"),
                            enabled = obj.optBoolean("enabled", false),
                            isBuiltIn = obj.optBoolean("isBuiltIn", false)
                        )
                    )
                }
            }
        }.getOrElse { defaultExtensions() }
    }

    private fun defaultBookmarks(): List<BookmarkItem> = listOf(
        BookmarkItem("ddg", "DuckDuckGo", "https://duckduckgo.com"),
        BookmarkItem("wiki", "Wikipedia", "https://en.wikipedia.org"),
        BookmarkItem("mdn", "MDN Web Docs", "https://developer.mozilla.org"),
        BookmarkItem("eff", "EFF Cover Your Tracks", "https://coveryourtracks.eff.org"),
        BookmarkItem("ip", "Check Proxy IP", "https://ifconfig.me")
    )

    private fun defaultExtensions(): List<BrowserExtension> = listOf(
        BrowserExtension(
            id = "ext_clean_focus",
            name = "Clean Media & Popups",
            description = "Hides floating video players, sticky newsletter modals, and clutter overlays.",
            matchPattern = "*",
            cssCode = """
                [class*="newsletter-popup"], [id*="newsletter-modal"], [class*="sticky-video"],
                [class*="floating-player"], .tp-modal, .tp-backdrop { display: none !important; }
                body { overflow: auto !important; }
            """.trimIndent(),
            jsCode = "",
            enabled = false,
            isBuiltIn = true
        ),
        BrowserExtension(
            id = "ext_reader_typography",
            name = "Comfortable Reading Width",
            description = "Improves paragraph line-height and readability on long-form web articles.",
            matchPattern = "*",
            cssCode = """
                article p, main p { line-height: 1.65 !important; letter-spacing: 0.01em !important; }
            """.trimIndent(),
            jsCode = "",
            enabled = false,
            isBuiltIn = true
        ),
        BrowserExtension(
            id = "ext_enable_copy_select",
            name = "Unlock Text Selection",
            description = "Restores copy, paste, and text selection on sites that disable context/select.",
            matchPattern = "*",
            cssCode = "* { -webkit-user-select: text !important; user-select: text !important; }",
            jsCode = """
                ['copy','cut','paste','selectstart','contextmenu'].forEach(function(ev){
                  document.addEventListener(ev, function(e){ e.stopPropagation(); }, true);
                });
            """.trimIndent(),
            enabled = false,
            isBuiltIn = true
        )
    )

    private fun parseHomeFavorites(raw: String): List<HomeFavoriteSite> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val url = obj.optString("url")
                    if (url.isNotBlank()) {
                        add(
                            HomeFavoriteSite(
                                id = obj.optString("id"),
                                title = obj.optString("title"),
                                url = url,
                                colorIndex = obj.optInt("colorIndex", i)
                            )
                        )
                    }
                }
            }
        }.getOrElse { defaultHomeFavorites() }
    }

    private fun parseHomeWidgets(raw: String): List<HomeWidgetItem> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val typeName = obj.optString("type")
                    val type = HomeWidgetType.entries.firstOrNull { it.name == typeName } ?: continue
                    add(
                        HomeWidgetItem(
                            id = obj.optString("id"),
                            type = type,
                            title = obj.optString("title", type.defaultTitle),
                            enabled = obj.optBoolean("enabled", false),
                            installedOffline = obj.optBoolean("installedOffline", true),
                            spanFullWidth = obj.optBoolean("spanFullWidth", type.defaultSpanFullWidth),
                            order = obj.optInt("order", i),
                            configJson = obj.optString("configJson", "{}")
                        )
                    )
                }
            }.sortedBy { it.order }
        }.getOrElse { defaultHomeWidgets() }
    }

    private fun parseSavedTabSession(raw: String): SavedTabSession {
        return runCatching {
            val obj = JSONObject(raw)
            val activeId = obj.optString("activeTabId", "")
            val arr = obj.optJSONArray("tabs") ?: JSONArray()
            val tabs = buildList {
                for (i in 0 until arr.length()) {
                    val t = arr.getJSONObject(i)
                    val id = t.optString("id")
                    if (id.isNotBlank()) {
                        add(
                            PersistedTabEntry(
                                id = id,
                                title = t.optString("title", "New Tab"),
                                url = t.optString("url", ""),
                                isDesktopMode = t.optBoolean("isDesktopMode", false),
                                isPwaStandalone = t.optBoolean("isPwaStandalone", false),
                                lastActiveAt = t.optLong("lastActiveAt", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }
            SavedTabSession(tabs = tabs, activeTabId = activeId)
        }.getOrElse { SavedTabSession() }
    }

    private fun defaultHomeFavorites(): List<HomeFavoriteSite> = listOf(
        HomeFavoriteSite("fav_ddg", "DuckDuckGo", "https://duckduckgo.com", 0),
        HomeFavoriteSite("fav_google", "Google", "https://www.google.com", 1),
        HomeFavoriteSite("fav_wiki", "Wikipedia", "https://en.wikipedia.org", 2),
        HomeFavoriteSite("fav_github", "GitHub", "https://github.com", 3)
    )

    private fun defaultHomeWidgets(): List<HomeWidgetItem> = listOf(
        HomeWidgetItem(
            id = "w_greeting",
            type = HomeWidgetType.GREETING,
            title = HomeWidgetType.GREETING.defaultTitle,
            enabled = true,
            installedOffline = true,
            spanFullWidth = true,
            order = 0
        ),
        HomeWidgetItem(
            id = "w_clock",
            type = HomeWidgetType.CLOCK,
            title = HomeWidgetType.CLOCK.defaultTitle,
            enabled = true,
            installedOffline = true,
            spanFullWidth = false,
            order = 1
        ),
        HomeWidgetItem(
            id = "w_ram",
            type = HomeWidgetType.MEMORY_RAM,
            title = HomeWidgetType.MEMORY_RAM.defaultTitle,
            enabled = true,
            installedOffline = true,
            spanFullWidth = false,
            order = 2
        ),
        HomeWidgetItem(
            id = "w_battery_cpu",
            type = HomeWidgetType.BATTERY_CPU,
            title = HomeWidgetType.BATTERY_CPU.defaultTitle,
            enabled = false,
            installedOffline = true,
            spanFullWidth = false,
            order = 3
        ),
        HomeWidgetItem(
            id = "w_weather",
            type = HomeWidgetType.WEATHER,
            title = HomeWidgetType.WEATHER.defaultTitle,
            enabled = false,
            installedOffline = false,
            spanFullWidth = false,
            order = 4,
            configJson = """{"city":"Tehran"}"""
        ),
        HomeWidgetItem(
            id = "w_market",
            type = HomeWidgetType.MARKET_CHART,
            title = HomeWidgetType.MARKET_CHART.defaultTitle,
            enabled = false,
            installedOffline = false,
            spanFullWidth = true,
            order = 5,
            configJson = """{"symbol":"EUR/USD"}"""
        ),
        HomeWidgetItem(
            id = "w_photo",
            type = HomeWidgetType.PHOTO_FRAME,
            title = HomeWidgetType.PHOTO_FRAME.defaultTitle,
            enabled = false,
            installedOffline = false,
            spanFullWidth = true,
            order = 6
        )
    )
}
