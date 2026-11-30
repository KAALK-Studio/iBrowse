package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.CredentialVaultCrypto
import com.example.download.BrowserDownloadManager
import com.example.model.BrowserExtension
import com.example.model.BrowserSettings
import com.example.model.TunnelMode
import com.example.privacy.AdBlockerEngine
import com.example.privacy.BlockCategory
import com.example.privacy.ExtensionEngine
import com.example.proxy.Socks5ProxyBridge
import com.example.proxy.V2RayUriParser
import com.example.viewmodel.BrowserViewModel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches iBrowse`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("iBrowse", appName)
    }

    @Test
    fun `ad blocker fast path blocks ad and tracker domains`() {
        val adRes = AdBlockerEngine.evaluateRequest(
            requestUrl = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
            pageHost = "example.com",
            adBlockEnabled = true
        )
        assertEquals(BlockCategory.AD, adRes.category)

        val localRes = AdBlockerEngine.evaluateRequest(
            requestUrl = "http://localhost:8080/app.js",
            pageHost = "localhost",
            adBlockEnabled = true
        )
        assertEquals(BlockCategory.NONE, localRes.category)

        val trackerRes = AdBlockerEngine.evaluateRequest(
            requestUrl = "https://www.google-analytics.com/analytics.js",
            pageHost = "example.com",
            adBlockEnabled = true
        )
        assertEquals(BlockCategory.TRACKER, trackerRes.category)
    }

    @Test
    fun `tracking query parameters are stripped cleanly`() {
        val (cleaned, count) = AdBlockerEngine.stripTrackingParameters(
            "https://example.com/article?id=42&utm_source=twitter&fbclid=12345"
        )
        assertEquals(2, count)
        assertEquals("https://example.com/article?id=42", cleaned)
    }

    @Test
    fun `shield script injects strict referrer policy and reader script builds`() {
        val shieldJs = AdBlockerEngine.buildCosmeticAndShieldScript(
            adBlockEnabled = true,
            blockCookieBanners = true,
            antiFingerprintEnabled = true,
            ecoGpuMode = false
        )
        assertTrue(shieldJs.contains("strict-origin-when-cross-origin"))
        val readerJs = AdBlockerEngine.buildReaderExtractionScript()
        assertTrue(readerJs.contains("paragraphs"))
    }

    @Test
    fun `download manager flags risky executables and allows standard documents`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dm = BrowserDownloadManager(context) { null }

        val (safeName, _, safeReason) = dm.inspectDownloadRisk(
            url = "https://example.org/report.pdf",
            contentDisposition = null,
            mimeType = "application/pdf"
        )
        assertEquals("report.pdf", safeName)
        assertNull(safeReason)

        val (apkName, _, apkReason) = dm.inspectDownloadRisk(
            url = "https://example.org/app-update.apk",
            contentDisposition = null,
            mimeType = "application/vnd.android.package-archive"
        )
        assertEquals("app-update.apk", apkName)
        assertNotNull(apkReason)
    }

    @Test
    fun `omnibox resolves domains with https upgrade and DuckDuckGo search`() {
        val settings = BrowserSettings(httpsUpgradeEnabled = true)
        assertEquals(
            "https://example.org",
            BrowserViewModel.resolveUserInputToUrl("example.org", settings)
        )
        val searchUrl = BrowserViewModel.resolveUserInputToUrl("privacy browser", settings)
        assertTrue(searchUrl.startsWith("https://duckduckgo.com/?q="))
    }

    @Test
    fun `incognito and closed tab restore maintain separation`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = BrowserViewModel(app)
        vm.navigateToInput("https://example.org")
        val firstTabId = vm.uiState.value.activeTabId

        vm.openPrivateTab("https://private.example.org")
        assertTrue(vm.uiState.value.activeTab.isIncognito)
        val privateTabId = vm.uiState.value.activeTabId

        // Closing private tab must NOT add to closedTabs restore stack
        vm.closeTab(privateTabId)
        assertTrue(vm.uiState.value.closedTabs.isEmpty())

        // Closing normal tab with URL adds to closedTabs and can be reopened
        vm.closeTab(firstTabId)
        assertEquals(1, vm.uiState.value.closedTabs.size)
        vm.reopenLastClosedTab()
        assertFalse(vm.uiState.value.activeTab.isIncognito)
        assertEquals("https://example.org", vm.uiState.value.activeTab.url)
        assertTrue(vm.uiState.value.closedTabs.isEmpty())
    }

    @Test
    fun `credential vault encrypt and decrypt roundtrip`() {
        val secret = "p@ssw0rd_123!"
        val encrypted = CredentialVaultCrypto.encrypt(secret)
        val decrypted = CredentialVaultCrypto.decrypt(encrypted)
        assertEquals(secret, decrypted)
    }

    @Test
    fun `socks5 bridge performs RFC1928 greeting and remote DNS connect`() {
        val bridge = Socks5ProxyBridge()
        val greetingIn = ByteArrayInputStream(byteArrayOf(0x05, 0x00))
        val greetingOut = ByteArrayOutputStream()
        bridge.performSocks5GreetingAndAuth(greetingIn, greetingOut, "", "")
        assertArrayEquals(byteArrayOf(0x05, 0x01, 0x00), greetingOut.toByteArray())

        val connectIn = ByteArrayInputStream(byteArrayOf(0x05, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
        val connectOut = ByteArrayOutputStream()
        bridge.performSocks5Connect(connectIn, connectOut, "example.com", 443)
        val sent = connectOut.toByteArray()
        assertEquals(0x05.toByte(), sent[0])
        assertEquals(0x01.toByte(), sent[1])
        assertEquals(0x03.toByte(), sent[3])
        assertEquals("example.com".length.toByte(), sent[4])
    }

    @Test
    fun `v2ray uri parser parses vless and trojan share links`() {
        val vless = V2RayUriParser.parse("vless://11111111-1111-1111-1111-111111111111@edge.example.com:443?type=ws&security=tls#MyNode")
        assertNotNull(vless)
        assertEquals("VLESS", vless?.scheme)
        assertEquals("edge.example.com", vless?.host)
        assertEquals(443, vless?.port)
        assertEquals("ws", vless?.network)
        assertEquals("tls", vless?.security)
        assertEquals("MyNode", vless?.remark)

        assertNull(V2RayUriParser.parse("http://not-v2ray.com"))
    }

    @Test
    fun `extension engine matches wildcard and domain rules and injects css and js`() {
        assertTrue(ExtensionEngine.matchesUrl("*", "https://news.ycombinator.com"))
        assertTrue(ExtensionEngine.matchesUrl("github.com", "https://gist.github.com/user"))
        assertFalse(ExtensionEngine.matchesUrl("github.com", "https://example.org"))

        val script = ExtensionEngine.buildInjectionScript(
            extensions = listOf(
                BrowserExtension(
                    id = "1",
                    name = "Test",
                    matchPattern = "github.com",
                    cssCode = "body { font-size: 15px; }",
                    jsCode = "console.log('ok');",
                    enabled = true
                ),
                BrowserExtension(
                    id = "2",
                    name = "Disabled",
                    matchPattern = "*",
                    jsCode = "alert(1);",
                    enabled = false
                )
            ),
            url = "https://github.com/trending"
        )
        assertNotNull(script)
        assertTrue(script!!.contains("font-size: 15px"))
        assertTrue(script.contains("console.log('ok')"))
        assertFalse(script.contains("alert(1)"))
    }

    @Test
    fun `quick direct proxy toggle remembers last proxy protocol`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = BrowserViewModel(app)
        val initialMode = vm.uiState.value.settings.proxyConfig.tunnelMode
        assertEquals(TunnelMode.SOCKS5, initialMode)

        vm.toggleDirectProxyQuick()
        assertEquals(TunnelMode.DIRECT, vm.uiState.value.settings.proxyConfig.tunnelMode)
        assertEquals(TunnelMode.SOCKS5, vm.uiState.value.settings.proxyConfig.lastProxyMode)

        vm.toggleDirectProxyQuick()
        assertEquals(TunnelMode.SOCKS5, vm.uiState.value.settings.proxyConfig.tunnelMode)
    }

    @Test
    fun `ad blocker parses easylist rules handles exceptions and blocks aggressive subdomains`() {
        val rules = AdBlockerEngine.parseFilterLines(
            sequenceOf(
                "! Comment line",
                "||promo-tracker.example^",
                "@@||safe.promo-tracker.example^",
                "0.0.0.0 bad-popup.example",
                "##.annoying-banner"
            )
        )
        assertTrue("promo-tracker.example" in rules.blockedDomains)
        assertTrue("safe.promo-tracker.example" in rules.exceptionDomains)
        assertTrue("bad-popup.example" in rules.blockedDomains)
        assertTrue(".annoying-banner" in rules.cosmeticSelectors)

        AdBlockerEngine.setDynamicRules(rules)
        try {
            assertEquals(
                BlockCategory.AD,
                AdBlockerEngine.evaluateRequest("https://cdn.promo-tracker.example/ad.js", "news.org", true).category
            )
            assertEquals(
                BlockCategory.NONE,
                AdBlockerEngine.evaluateRequest("https://safe.promo-tracker.example/app.js", "news.org", true).category
            )
            assertEquals(
                BlockCategory.AD,
                AdBlockerEngine.evaluateRequest("https://ads.some-news-site.org/banner.js", "some-news-site.org", true, aggressiveMode = true).category
            )
            assertEquals(
                BlockCategory.AD,
                AdBlockerEngine.evaluateRequest("https://ua.yektanet.com/static/yn_bnr.js", "site.ir", true).category
            )
            assertEquals(
                BlockCategory.AD,
                AdBlockerEngine.evaluateRequest("https://cdn.tapsell.ir/sdk.js", "site.ir", true).category
            )
        } finally {
            AdBlockerEngine.setDynamicRules(com.example.privacy.DynamicFilterRules())
        }
    }

    @Test
    fun `document start script includes popup window guard and notification denial`() {
        val docStart = AdBlockerEngine.buildDocumentStartScript(
            adBlockEnabled = true,
            aggressiveAdBlock = true,
            blockPopups = true,
            blockCookieBanners = true,
            antiFingerprintEnabled = true,
            ecoGpuMode = false
        )
        assertTrue(docStart.contains("window.open"))
        assertTrue(docStart.contains("Notification.requestPermission"))
        assertTrue(docStart.contains("MutationObserver"))
        assertTrue(docStart.contains("yektanet"))
    }

    @Test
    fun `quick ad block switch updates state cleanly`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = BrowserViewModel(app)
        assertTrue(vm.uiState.value.settings.adBlockEnabled)

        vm.toggleAdBlockQuick(false)
        assertFalse(vm.uiState.value.settings.adBlockEnabled)

        vm.toggleAdBlockQuick(true)
        assertTrue(vm.uiState.value.settings.adBlockEnabled)
    }
}
