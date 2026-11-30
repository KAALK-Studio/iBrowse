package com.example.privacy

import android.net.Uri
import android.webkit.WebResourceResponse
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

enum class BlockCategory {
    NONE,
    AD,
    TRACKER
}

data class BlockCheckResult(
    val category: BlockCategory,
    val matchedRule: String? = null
)

data class DynamicFilterRules(
    val blockedDomains: Set<String> = emptySet(),
    val exceptionDomains: Set<String> = emptySet(),
    val cosmeticSelectors: List<String> = emptyList()
)

object AdBlockerEngine {

    private val dynamicRulesRef = AtomicReference(DynamicFilterRules())

    private val adDomains: Set<String> = hashSetOf(
        // Global Ad Networks & Exchanges
        "doubleclick.net",
        "2mdn.net",
        "adservice.google.com",
        "googlesyndication.com",
        "googleadservices.com",
        "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com",
        "ade.googlesyndication.com",
        "admob.com",
        "app-measurement.com",
        "adnxs.com",
        "ads.yahoo.com",
        "advertising.com",
        "adcolony.com",
        "applovin.com",
        "applvn.com",
        "criteo.com",
        "criteo.net",
        "outbrain.com",
        "outbrainimg.com",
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
        "amazon-adsystem.com",
        "aaxads.com",
        "adform.net",
        "adroll.com",
        "bidswitch.net",
        "revcontent.com",
        "mgid.com",
        "lijit.com",
        "sovrn.com",
        "33across.com",
        "indexww.com",
        "contextweb.com",
        "yieldmo.com",
        "conversantmedia.com",
        "teads.tv",
        "spotxchange.com",
        "spotx.tv",
        "fwmrm.net",
        "smartclip.net",
        "undertone.com",
        "zemanta.com",
        "nativo.com",
        "buysellads.com",
        "carbonads.com",
        "carbonads.net",
        "adhigh.net",
        "adsafeprotected.com",
        "doubleverify.com",
        "serving-sys.com",
        "mathtag.com",
        "turn.com",
        "tremorhub.com",
        "gumgum.com",
        "kargo.com",
        "sonobi.com",
        "rhythmone.com",
        "vungle.com",
        "unityads.unity3d.com",
        "ironsrc.com",
        "chartboost.com",
        "fyber.com",
        "mopub.com",
        "inmobi.com",
        "flurry.com",

        // Pop-under, Redirect, Push-Ad & Aggressive Mobile Ad Networks
        "propellerads.com",
        "propu.sh",
        "popads.net",
        "popcash.net",
        "exoclick.com",
        "exosrv.com",
        "realsrv.com",
        "juicyads.com",
        "trafficjunky.net",
        "tsyndicate.com",
        "adsterra.com",
        "highperformanceformat.com",
        "profitabledisplaynetwork.com",
        "hilltopads.net",
        "monetag.com",
        "acscdn.com",
        "onclkds.com",
        "adcash.com",
        "bidvertiser.com",
        "adspyglass.com",
        "clickadu.com",
        "onclickalgo.com",
        "onclicktop.com",
        "admaven.com",
        "pushwoosh.com",
        "onesignal.com",
        "gravitec.net",
        "izooto.com",
        "pushnami.com",
        "pushengage.com",
        "webpushs.com",
        "foxpush.com",

        // Iranian / Regional Ad & Push Networks
        "yektanet.com",
        "ua.yektanet.com",
        "cdn.yektanet.com",
        "native.yektanet.com",
        "tapsell.ir",
        "api.tapsell.ir",
        "cdn.tapsell.ir",
        "sabavision.com",
        "plus.sabavision.com",
        "mediaad.org",
        "s1.mediaad.org",
        "kaprila.com",
        "anetwork.ir",
        "adnegah.net",
        "clickyab.com",
        "najva.com",
        "app.najva.com",
        "pushe.co",
        "dezhfa.com",
        "adtrace.io",
        "metrix.ir",
        "cheshmak.me",
        "chabok.io",
        "sanapay.ir",
        "adro.co",
        "adgard.ir",
        "dadpardaz.com"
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
        "static.ads-twitter.com",
        "sc-static.net",
        "tr.snapchat.com",
        "ct.pinterest.com",
        "px.ads.linkedin.com",
        "snap.licdn.com",
        "bat.bing.com",
        "hotjar.com",
        "static.hotjar.com",
        "script.hotjar.com",
        "mixpanel.com",
        "api.mixpanel.com",
        "cdn.mxpnl.com",
        "amplitude.com",
        "api.amplitude.com",
        "api2.amplitude.com",
        "scorecardresearch.com",
        "sb.scorecardresearch.com",
        "quantserve.com",
        "pixel.quantserve.com",
        "quantcount.com",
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
        "yandex.st",
        "an.yandex.ru",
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
        "2o7.net",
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
        "luckyorange.com",
        "inspectlet.com",
        "optimizely.com",
        "onetrust.com",
        "cdn.cookielaw.org",
        "cookiebot.com",
        "consent.cookiebot.com",
        "trustarc.com",
        "quantcast.mgr.consensu.org",
        "coinhive.com"
    )

    private val aggressiveAdSubdomainLabels: Set<String> = hashSetOf(
        "ad",
        "ads",
        "adv",
        "adx",
        "adserver",
        "adservice",
        "adsense",
        "banner",
        "banners",
        "pop",
        "pops",
        "popup",
        "popunder",
        "promo",
        "sponsor",
        "yektanet",
        "tapsell",
        "sabavision"
    )

    private val aggressiveTrackerSubdomainLabels: Set<String> = hashSetOf(
        "track",
        "tracker",
        "tracking",
        "telemetry",
        "metrics",
        "pixel",
        "beacon",
        "analytics",
        "stat",
        "stats",
        "log",
        "logs"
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
        "__s",
        "ref_src",
        "yn_ref",
        "yektanet_id"
    )

    private val thirdPartyAdPathHints = listOf(
        "/pagead/",
        "/adserver",
        "/adsense",
        "/adframe",
        "/banner_ad",
        "/sponsored/",
        "/popunder",
        "/prebid",
        "/vast",
        "/vpaid",
        "/preroll",
        "doubleclick",
        "googlesyndication",
        "adsbygoogle",
        "yektanet",
        "tapsell",
        "sabavision",
        "mediaad"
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
        "/pixel?",
        "/matomo.js",
        "/piwik.js"
    )

    private val aggressiveFirstPartyPathHints = listOf(
        "/pagead/",
        "/adsbygoogle",
        "/adserver",
        "/adframe",
        "/popunder",
        "/vast.xml",
        "/vpaid",
        "/gtag/js",
        "/fbevents.js",
        "yektanet",
        "tapsell",
        "sabavision"
    )

    fun setDynamicRules(rules: DynamicFilterRules) {
        dynamicRulesRef.set(rules)
    }

    fun builtInRuleCount(): Int = adDomains.size + trackerDomains.size

    fun totalRuleCount(): Int {
        val dyn = dynamicRulesRef.get()
        return builtInRuleCount() + dyn.blockedDomains.size + dyn.cosmeticSelectors.size
    }

    fun parseFilterLines(lines: Sequence<String>, maxDomains: Int = 80_000, maxSelectors: Int = 600): DynamicFilterRules {
        val blocked = HashSet<String>(minOf(maxDomains, 8192))
        val exceptions = HashSet<String>(256)
        val selectors = LinkedHashSet<String>(minOf(maxSelectors, 256))

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("!") || line.startsWith("# ") || line.startsWith("[")) {
                continue
            }
            if (line.startsWith("##") && !line.contains(":has(") && !line.contains(":xpath")) {
                val sel = line.substring(2).trim()
                if (sel.length in 3..90 && selectors.size < maxSelectors) {
                    selectors.add(sel)
                }
                continue
            }
            if (line.startsWith("@@||")) {
                extractAdblockHost(line.substring(4))?.let { exceptions.add(it) }
                continue
            }
            if (line.startsWith("||")) {
                if (blocked.size < maxDomains) {
                    extractAdblockHost(line.substring(2))?.let { blocked.add(it) }
                }
                continue
            }
            if (line.startsWith("0.0.0.0 ") || line.startsWith("127.0.0.1 ")) {
                if (blocked.size < maxDomains) {
                    val host = line.substringAfter(' ').substringBefore('#').trim().lowercase(Locale.US)
                    if (isValidDomainToken(host) && host != "localhost" && host != "0.0.0.0") {
                        blocked.add(host)
                    }
                }
            }
        }
        return DynamicFilterRules(
            blockedDomains = blocked,
            exceptionDomains = exceptions,
            cosmeticSelectors = selectors.toList()
        )
    }

    private fun extractAdblockHost(afterPrefix: String): String? {
        val stopIdx = afterPrefix.indexOfAny(charArrayOf('^', '/', '$', '*', '|'))
        val candidate = (if (stopIdx >= 0) afterPrefix.substring(0, stopIdx) else afterPrefix)
            .trim()
            .lowercase(Locale.US)
        if (!isValidDomainToken(candidate)) return null
        if (afterPrefix.contains("$")) {
            val opts = afterPrefix.substringAfter('$').lowercase(Locale.US)
            if (opts.contains("badfilter")) return null
        }
        return candidate
    }

    private fun isValidDomainToken(token: String): Boolean {
        if (token.length < 4 || token.length > 180 || !token.contains('.')) return false
        for (c in token) {
            if (!(c in 'a'..'z' || c in '0'..'9' || c == '.' || c == '-')) return false
        }
        return !token.startsWith('.') && !token.endsWith('.')
    }

    /**
     * Zero-Uri-allocation fast path for Chromium IO-thread request filtering.
     */
    fun evaluateRequest(
        requestUrl: String,
        pageHost: String?,
        adBlockEnabled: Boolean,
        aggressiveMode: Boolean = true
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

        val dynamicRules = dynamicRulesRef.get()
        if (dynamicRules.exceptionDomains.isNotEmpty()) {
            findMatchingDomain(host, dynamicRules.exceptionDomains)?.let {
                return BlockCheckResult(BlockCategory.NONE)
            }
        }

        findMatchingDomain(host, adDomains)?.let {
            return BlockCheckResult(BlockCategory.AD, it)
        }
        findMatchingDomain(host, trackerDomains)?.let {
            return BlockCheckResult(BlockCategory.TRACKER, it)
        }
        if (dynamicRules.blockedDomains.isNotEmpty()) {
            findMatchingDomain(host, dynamicRules.blockedDomains)?.let {
                return BlockCheckResult(BlockCategory.AD, it)
            }
        }

        val normalizedPageHost = pageHost?.lowercase(Locale.US)
        val isThirdParty = normalizedPageHost != null &&
            host != normalizedPageHost &&
            !host.endsWith(".$normalizedPageHost") &&
            !normalizedPageHost.endsWith(".$host")

        val lowerUrl = requestUrl.lowercase(Locale.US)

        if (aggressiveMode) {
            val firstLabel = host.substringBefore('.')
            if (firstLabel in aggressiveAdSubdomainLabels) {
                return BlockCheckResult(BlockCategory.AD, "sub:$firstLabel")
            }
            if (firstLabel in aggressiveTrackerSubdomainLabels) {
                return BlockCheckResult(BlockCategory.TRACKER, "sub:$firstLabel")
            }
            for (i in aggressiveFirstPartyPathHints.indices) {
                val hint = aggressiveFirstPartyPathHints[i]
                if (lowerUrl.contains(hint)) return BlockCheckResult(BlockCategory.AD, hint)
            }
        }

        if (isThirdParty) {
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

    fun buildDocumentStartScript(
        adBlockEnabled: Boolean,
        aggressiveAdBlock: Boolean,
        blockPopups: Boolean,
        blockCookieBanners: Boolean,
        antiFingerprintEnabled: Boolean,
        ecoGpuMode: Boolean
    ): String {
        val cosmeticAndShield = buildCosmeticAndShieldScript(
            adBlockEnabled = adBlockEnabled,
            blockCookieBanners = blockCookieBanners,
            antiFingerprintEnabled = antiFingerprintEnabled,
            ecoGpuMode = ecoGpuMode,
            aggressiveAdBlock = aggressiveAdBlock,
            allowReapply = true
        )

        val popupAndBeaconShield = if (adBlockEnabled || blockPopups) {
            """
            (function(){
              if (window.__ibrowsePreShield) return;
              window.__ibrowsePreShield = true;
              const blockPopups = ${if (blockPopups) "true" else "false"};
              const adBlock = ${if (adBlockEnabled) "true" else "false"};
              const adHints = /(doubleclick|googlesyndication|yektanet|tapsell|sabavision|mediaad|popads|popcash|propellerads|adsterra|exoclick|monetag|taboola|outbrain|mgid|onclick|popunder|redirect)/i;

              if (blockPopups) {
                const origOpen = window.open;
                window.open = function(url, target, features) {
                  try {
                    const u = String(url || '');
                    if (!u || u === 'about:blank' || adHints.test(u)) return null;
                  } catch(_) { return null; }
                  return origOpen ? origOpen.apply(window, arguments) : null;
                };
                try {
                  if (window.Notification) {
                    Notification.requestPermission = function(cb) {
                      if (typeof cb === 'function') cb('denied');
                      return Promise.resolve('denied');
                    };
                  }
                } catch(_) {}
              }

              if (adBlock && navigator.sendBeacon) {
                const origBeacon = navigator.sendBeacon.bind(navigator);
                navigator.sendBeacon = function(url, data) {
                  try {
                    const u = String(url || '');
                    if (/(analytics|telemetry|collect|pixel|beacon|gtag|yektanet|clarity|yandex|segment|mixpanel|amplitude|hotjar|facebook)/i.test(u)) {
                      return true;
                    }
                  } catch(_) {}
                  return origBeacon(url, data);
                };
              }
            })();
            """.trimIndent()
        } else ""

        return """
            $popupAndBeaconShield
            $cosmeticAndShield
        """.trimIndent()
    }

    fun buildCosmeticAndShieldScript(
        adBlockEnabled: Boolean,
        blockCookieBanners: Boolean,
        antiFingerprintEnabled: Boolean,
        ecoGpuMode: Boolean,
        aggressiveAdBlock: Boolean = true,
        allowReapply: Boolean = false
    ): String {
        val cssRules = StringBuilder()

        if (adBlockEnabled) {
            cssRules.append(
                "ins.adsbygoogle, [id^=\"div-gpt-ad\"], [id^=\"google_ads_iframe\"], " +
                    "[class*=\"yektanet\" i], [id*=\"yektanet\" i], [class*=\"yn-\"], [id^=\"yn-\"], " +
                    "[class*=\"tapsell\" i], [id*=\"tapsell\" i], [class*=\"sabavision\" i], [id*=\"sabavision\" i], " +
                    "[class*=\"mediaad\" i], [id*=\"mediaad\" i], [id^=\"kaprila\" i], [class*=\"kaprila\" i], " +
                    "[data-ad-slot], [data-ad-client], [data-ad-unit], [data-taboola], [id*=\"taboola\" i], " +
                    "[class*=\"taboola\" i], [id*=\"outbrain\" i], [class*=\"outbrain\" i], [id*=\"mgid\" i], " +
                    ".ad-banner, .ad-container, .ad-wrapper, .adsbox, .sponsored-ad, amp-ad, amp-sticky-ad, " +
                    "iframe[src*=\"doubleclick\"], iframe[src*=\"googlesyndication\"], iframe[src*=\"yektanet\"], " +
                    "iframe[src*=\"tapsell\"], iframe[src*=\"sabavision\"] { " +
                    "display: none !important; visibility: hidden !important; height: 0 !important; min-height: 0 !important; pointer-events: none !important; } "
            )
            if (aggressiveAdBlock) {
                cssRules.append(
                    "[class*=\"sticky-ad\" i], [id*=\"sticky-ad\" i], [class*=\"floating-ad\" i], " +
                        "[id*=\"floating-ad\" i], [class*=\"popup-ad\" i], [id*=\"popup-ad\" i], " +
                        "[class*=\"banner-ad\" i], [id*=\"banner-ad\" i], [class*=\"native-ad\" i], " +
                        "[aria-label=\"advertisement\" i], [aria-label=\"Sponsored\" i] { " +
                        "display: none !important; height: 0 !important; pointer-events: none !important; } "
                )
            }
            val dynamicSelectors = dynamicRulesRef.get().cosmeticSelectors
            if (dynamicSelectors.isNotEmpty()) {
                val safeChunk = dynamicSelectors.take(250).joinToString(", ")
                if (safeChunk.isNotBlank()) {
                    cssRules.append(
                        "$safeChunk { display: none !important; height: 0 !important; visibility: hidden !important; } "
                    )
                }
            }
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

        val escapedCss = JSONObject.quote(cssRules.toString())

        val fingerprintShim = if (antiFingerprintEnabled) {
            """
            try {
              Object.defineProperty(navigator, 'doNotTrack', { get: function() { return '1'; }, configurable: true });
              Object.defineProperty(navigator, 'globalPrivacyControl', { get: function() { return true; }, configurable: true });
              if (navigator.deviceMemory && navigator.deviceMemory > 4) {
                Object.defineProperty(navigator, 'deviceMemory', { get: function() { return 4; }, configurable: true });
              }
              if (navigator.hardwareConcurrency && navigator.hardwareConcurrency > 4) {
                Object.defineProperty(navigator, 'hardwareConcurrency', { get: function() { return 4; }, configurable: true });
              }
              if (window.HTMLCanvasElement && !window.__ibrowseCanvasHardened) {
                window.__ibrowseCanvasHardened = true;
                const origToDataURL = HTMLCanvasElement.prototype.toDataURL;
                HTMLCanvasElement.prototype.toDataURL = function() {
                  try {
                    if (this.width <= 300 && this.height <= 120) {
                      const ctx = this.getContext('2d');
                      if (ctx) {
                        const img = ctx.getImageData(0, 0, 1, 1);
                        img.data[0] = (img.data[0] ^ 1) & 255;
                        ctx.putImageData(img, 0, 0);
                      }
                    }
                  } catch(_) {}
                  return origToDataURL.apply(this, arguments);
                };
              }
              if (!document.querySelector('meta[name="referrer"]')) {
                const targetParent = document.head || document.documentElement;
                if (targetParent) {
                  const refMeta = document.createElement('meta');
                  refMeta.name = 'referrer';
                  refMeta.content = 'strict-origin-when-cross-origin';
                  targetParent.appendChild(refMeta);
                }
              }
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

        val guardCheck = if (allowReapply) "" else "if (window.__ibrowseShield) return; window.__ibrowseShield = true;"

        return """
            (function() {
              $guardCheck
              const css = $escapedCss;
              function applyShieldStyle() {
                if (css.length === 0) return;
                const parent = document.head || document.documentElement;
                if (!parent) return;
                let st = document.getElementById('__ibrowse_shield_style');
                if (!st) {
                  st = document.createElement('style');
                  st.id = '__ibrowse_shield_style';
                  st.textContent = css;
                  parent.appendChild(st);
                } else if (st.textContent !== css) {
                  st.textContent = css;
                }
              }
              applyShieldStyle();
              if (!window.__ibrowseShieldObserver && window.MutationObserver) {
                window.__ibrowseShieldObserver = true;
                let scheduled = false;
                const obs = new MutationObserver(function() {
                  if (scheduled) return;
                  scheduled = true;
                  setTimeout(function() {
                    scheduled = false;
                    applyShieldStyle();
                    $scrollUnlock
                  }, 120);
                });
                const rootNode = document.documentElement || document;
                if (rootNode) {
                  obs.observe(rootNode, { childList: true, subtree: true });
                }
              }
              $fingerprintShim
              $scrollUnlock
            })();
        """.trimIndent()
    }

    fun buildReaderExtractionScript(): String = """
        (function() {
          const root = document.querySelector('article, main, [role="main"], .post-content, .article-body') || document.body;
          if (!root) return JSON.stringify({ title: document.title || '', byline: '', paragraphs: [] });
          const titleEl = document.querySelector('h1') || document.querySelector('title');
          const bylineEl = document.querySelector('[rel="author"], .author, .byline, time');
          const blocks = root.querySelectorAll('h2, h3, p, blockquote, li');
          const paragraphs = [];
          const seen = new Set();
          for (const el of blocks) {
            if (el.closest('nav, header, footer, aside, script, style, .ad-container, .adsbox')) continue;
            const txt = (el.innerText || '').replace(/\s+/g, ' ').trim();
            if (txt.length >= 28 && !seen.has(txt)) {
              seen.add(txt);
              paragraphs.push(txt);
              if (paragraphs.length >= 120) break;
            }
          }
          if (paragraphs.length === 0 && root.innerText) {
            const fallback = root.innerText.split(/\n+/).map(s => s.trim()).filter(s => s.length >= 28).slice(0, 80);
            paragraphs.push(...fallback);
          }
          return JSON.stringify({
            title: (titleEl && titleEl.innerText ? titleEl.innerText.trim() : document.title) || 'Article',
            byline: bylineEl && bylineEl.innerText ? bylineEl.innerText.trim() : '',
            paragraphs: paragraphs
          });
        })();
    """.trimIndent()
}
