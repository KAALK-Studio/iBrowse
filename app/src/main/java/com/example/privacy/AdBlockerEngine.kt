package com.example.privacy

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.Locale

enum class BlockCategory {
    NONE,
    AD,
    TRACKER
}

data class BlockCheckResult(
    val category: BlockCategory,
    val matchedRule: String? = null
)

object AdBlockerEngine {

    private val adDomains: Set<String> = hashSetOf(
        "doubleclick.net",
        "adservice.google.com",
        "googlesyndication.com",
        "googleadservices.com",
        "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com",
        "ade.googlesyndication.com",
        "adnxs.com",
        "ads.yahoo.com",
        "advertising.com",
        "adcolony.com",
        "applovin.com",
        "applvn.com",
        "criteo.com",
        "criteo.net",
        "outbrain.com",
        "taboola.com",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "adsrvr.org",
        "casalemedia.com",
        "smartadserver.com",
        "sharethrough.com",
        "triplelift.com",
        "media.net",
        "admob.com",
        "amazon-adsystem.com",
        "aaxads.com",
        "adform.net",
        "adroll.com",
        "bidswitch.net",
        "revcontent.com",
        "mgid.com",
        "propellerads.com",
        "popads.net",
        "popcash.net",
        "exoclick.com",
        "juicyads.com",
        "yektanet.com",
        "ua.yektanet.com",
        "cdn.yektanet.com",
        "tapsell.ir",
        "api.tapsell.ir",
        "sabavision.com",
        "mediaad.org",
        "s1.mediaad.org",
        "kaprila.com",
        "anetwork.ir",
        "adnegah.net",
        "clickyab.com",
        "najva.com",
        "pushe.co",
        "dezhfa.com",
        "adtrace.io",
        "metrix.ir"
    )

    private val trackerDomains: Set<String> = hashSetOf(
        "google-analytics.com",
        "ssl.google-analytics.com",
        "www.google-analytics.com",
        "analytics.google.com",
        "googletagmanager.com",
        "www.googletagmanager.com",
        "connect.facebook.net",
        "pixel.facebook.com",
        "an.facebook.com",
        "analytics.tiktok.com",
        "ads-twitter.com",
        "analytics.twitter.com",
        "hotjar.com",
        "static.hotjar.com",
        "mixpanel.com",
        "api.mixpanel.com",
        "amplitude.com",
        "api.amplitude.com",
        "scorecardresearch.com",
        "sb.scorecardresearch.com",
        "quantserve.com",
        "pixel.quantserve.com",
        "branch.io",
        "app.link",
        "adjust.com",
        "app.adjust.com",
        "appsflyer.com",
        "t.appsflyer.com",
        "sentry.io",
        "browser.sentry-cdn.com",
        "bugsnag.com",
        "clarity.ms",
        "www.clarity.ms",
        "mc.yandex.ru",
        "metrika.yandex.ru",
        "moatads.com",
        "chartbeat.com",
        "static.chartbeat.com",
        "newrelic.com",
        "js-agent.newrelic.com",
        "bam.nr-data.net",
        "segment.io",
        "segment.com",
        "api.segment.io",
        "cdn.segment.com",
        "omtrdc.net",
        "demdex.net",
        "krxd.net",
        "bluekai.com",
        "exelator.com",
        "rlcdn.com",
        "tapad.com",
        "fullstory.com",
        "logrocket.com",
        "heap.io",
        "heapanalytics.com",
        "mouseflow.com",
        "crazyegg.com",
        "optimizely.com",
        "onetrust.com",
        "cdn.cookielaw.org",
        "cookiebot.com",
        "consent.cookiebot.com",
        "trustarc.com",
        "coinhive.com"
    )

    private val trackingQueryParams: Set<String> = hashSetOf(
        "utm_source",
        "utm_medium",
        "utm_campaign",
        "utm_term",
        "utm_content",
        "utm_id",
        "fbclid",
        "gclid",
        "dclid",
        "gbraid",
        "wbraid",
        "yclid",
        "mc_cid",
        "mc_eid",
        "igshid",
        "_hsenc",
        "_hsmi",
        "vero_id",
        "mkt_tok",
        "oly_anon_id",
        "oly_enc_id",
        "__s"
    )

    private val thirdPartyAdPathHints = listOf(
        "/pagead/",
        "/adserver",
        "/adsense",
        "/adframe",
        "/banner_ad",
        "/sponsored/",
        "doubleclick",
        "googlesyndication",
        "/prebid"
    )

    private val thirdPartyTrackerPathHints = listOf(
        "/gtag/js",
        "/analytics.js",
        "/fbevents.js",
        "/telemetry",
        "/tracking/",
        "/beacon",
        "/collect?",
        "/pixel.gif",
        "/pixel?"
    )

    /**
     * Zero-Uri-allocation fast path for Chromium IO-thread request filtering.
     */
    fun evaluateRequest(
        requestUrl: String,
        pageHost: String?,
        adBlockEnabled: Boolean
    ): BlockCheckResult {
        if (!adBlockEnabled || requestUrl.length < 10) return BlockCheckResult(BlockCategory.NONE)
        if (!requestUrl.startsWith("http", ignoreCase = true)) return BlockCheckResult(BlockCategory.NONE)

        val schemeEnd = requestUrl.indexOf("://")
        if (schemeEnd !in 4..5) return BlockCheckResult(BlockCategory.NONE)

        val hostStart = schemeEnd + 3
        val slashIdx = requestUrl.indexOf('/', hostStart)
        val authorityEnd = if (slashIdx == -1) requestUrl.length else slashIdx
        val colonIdx = requestUrl.indexOf(':', hostStart)
        val hostEnd = if (colonIdx != -1 && colonIdx < authorityEnd) colonIdx else authorityEnd
        if (hostEnd <= hostStart) return BlockCheckResult(BlockCategory.NONE)

        val host = requestUrl.substring(hostStart, hostEnd).lowercase(Locale.US)
        if (host == "localhost" || host == "127.0.0.1") return BlockCheckResult(BlockCategory.NONE)

        findMatchingDomain(host, adDomains)?.let {
            return BlockCheckResult(BlockCategory.AD, it)
        }
        findMatchingDomain(host, trackerDomains)?.let {
            return BlockCheckResult(BlockCategory.TRACKER, it)
        }

        val normalizedPageHost = pageHost?.lowercase(Locale.US)
        val isThirdParty = normalizedPageHost != null &&
            host != normalizedPageHost &&
            !host.endsWith(".$normalizedPageHost") &&
            !normalizedPageHost.endsWith(".$host")

        if (isThirdParty) {
            val lowerUrl = requestUrl.lowercase(Locale.US)
            for (i in thirdPartyAdPathHints.indices) {
                val hint = thirdPartyAdPathHints[i]
                if (lowerUrl.contains(hint)) return BlockCheckResult(BlockCategory.AD, hint)
            }
            for (i in thirdPartyTrackerPathHints.indices) {
                val hint = thirdPartyTrackerPathHints[i]
                if (lowerUrl.contains(hint)) return BlockCheckResult(BlockCategory.TRACKER, hint)
            }
        }

        return BlockCheckResult(BlockCategory.NONE)
    }

    private fun findMatchingDomain(host: String, domainSet: Set<String>): String? {
        var current = host
        while (current.isNotEmpty()) {
            if (current in domainSet) return current
            val dotIndex = current.indexOf('.')
            if (dotIndex < 0 || dotIndex + 1 >= current.length) break
            current = current.substring(dotIndex + 1)
        }
        return null
    }

    fun emptyBlockedResponse(requestUrl: String): WebResourceResponse {
        val lower = requestUrl.lowercase(Locale.US)
        val mimeType = when {
            lower.endsWith(".js") || lower.contains(".js?") -> "application/javascript"
            lower.endsWith(".css") || lower.contains(".css?") -> "text/css"
            lower.endsWith(".html") || lower.endsWith(".htm") -> "text/html"
            else -> "text/plain"
        }
        return WebResourceResponse(
            mimeType,
            "utf-8",
            200,
            "Blocked",
            mapOf("Cache-Control" to "no-store"),
            ByteArrayInputStream(ByteArray(0))
        )
    }

    fun stripTrackingParameters(rawUrl: String): Pair<String, Int> {
        if (!rawUrl.contains('?')) return rawUrl to 0
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return rawUrl to 0
        val queryNames = runCatching { uri.queryParameterNames }.getOrNull() ?: return rawUrl to 0
        if (queryNames.isEmpty()) return rawUrl to 0

        var removedCount = 0
        val cleanNames = mutableListOf<String>()
        for (name in queryNames) {
            if (name.lowercase(Locale.US) in trackingQueryParams) {
                removedCount++
            } else {
                cleanNames.add(name)
            }
        }
        if (removedCount == 0) return rawUrl to 0

        val builder = uri.buildUpon().clearQuery()
        for (name in cleanNames) {
            for (value in uri.getQueryParameters(name)) {
                builder.appendQueryParameter(name, value)
            }
        }
        return builder.build().toString() to removedCount
    }

    fun buildCosmeticAndShieldScript(
        adBlockEnabled: Boolean,
        blockCookieBanners: Boolean,
        antiFingerprintEnabled: Boolean,
        ecoGpuMode: Boolean
    ): String {
        val cssRules = StringBuilder()

        if (adBlockEnabled) {
            cssRules.append(
                "ins.adsbygoogle, [id^=\"div-gpt-ad\"], [id^=\"google_ads_iframe\"], " +
                    "[class*=\"yektanet\" i], [id*=\"yektanet\" i], [data-ad-slot], " +
                    ".ad-banner, .ad-container, .adsbox, .sponsored-ad, amp-ad { " +
                    "display: none !important; visibility: hidden !important; height: 0 !important; min-height: 0 !important; } "
            )
        }

        if (blockCookieBanners) {
            cssRules.append(
                "#onetrust-banner-sdk, #onetrust-consent-sdk, #CybotCookiebotDialog, " +
                    ".cc-window, .cc-banner, .cookie-consent, #cookie-consent, #cookie-banner, " +
                    ".cookie-banner, #cookie-notice, .cookie-notice, #gdpr-banner, .gdpr-banner, " +
                    ".fc-consent-root, .qc-cmp2-container, [id*=\"cookie-modal\" i], " +
                    "[class*=\"cookie-popup\" i] { " +
                    "display: none !important; pointer-events: none !important; } "
            )
        }

        if (ecoGpuMode) {
            cssRules.append(
                "*, *::before, *::after { " +
                    "animation-duration: 0.001ms !important; " +
                    "animation-iteration-count: 1 !important; " +
                    "transition-duration: 0.001ms !important; " +
                    "scroll-behavior: auto !important; } "
            )
        }

        val escapedCss = cssRules.toString().replace("'", "\\'")

        val fingerprintShim = if (antiFingerprintEnabled) {
            """
            try {
              Object.defineProperty(navigator, 'doNotTrack', { get: function() { return '1'; }, configurable: true });
              Object.defineProperty(navigator, 'globalPrivacyControl', { get: function() { return true; }, configurable: true });
            } catch (_) {}
            """.trimIndent()
        } else ""

        val scrollUnlock = if (blockCookieBanners) {
            """
            try {
              if (document.body && getComputedStyle(document.body).overflow === 'hidden') {
                const hasCookieOverlay = document.querySelector('#onetrust-consent-sdk, #CybotCookiebotDialog, .fc-consent-root, .qc-cmp2-container');
                if (hasCookieOverlay) {
                  document.body.style.setProperty('overflow', 'auto', 'important');
                  document.documentElement.style.setProperty('overflow', 'auto', 'important');
                }
              }
            } catch (_) {}
            """.trimIndent()
        } else ""

        return """
            (function() {
              if (window.__ibrowseShield) return;
              window.__ibrowseShield = true;
              const css = '$escapedCss';
              if (css.length > 0) {
                const style = document.createElement('style');
                style.id = '__ibrowse_shield_style';
                style.textContent = css;
                (document.head || document.documentElement).appendChild(style);
              }
              $fingerprintShim
              $scrollUnlock
            })();
        """.trimIndent()
    }
}
