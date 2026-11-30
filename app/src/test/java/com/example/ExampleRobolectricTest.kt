package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.CredentialVaultCrypto
import com.example.model.BrowserSettings
import com.example.privacy.AdBlockerEngine
import com.example.privacy.BlockCategory
import com.example.proxy.Socks5ProxyBridge
import com.example.viewmodel.BrowserViewModel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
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
}
