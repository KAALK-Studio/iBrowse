package com.example.privacy

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL

object FilterListUpdater {

    private const val CACHE_FILE_NAME = "ibrowse_filter_lists.txt"
    private const val MAX_BYTES_PER_LIST = 2_500_000

    private val filterSources = listOf(
        // Peter Lowe's Ad and tracking server list (AdBlock format)
        "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=adblockplus&showintro=0&mimetype=plaintext",
        // HaGeZi Light Multi (AdBlock format)
        "https://cdn.jsdelivr.net/gh/hagezi/dns-blocklists@latest/adblock/light.txt",
        // PersianBlocker (Iranian Ads & Trackers)
        "https://raw.githubusercontent.com/MasterKia/PersianBlocker/main/PersianBlocker.txt"
    )

    fun loadCachedFilters(context: Context): Int {
        val file = File(context.filesDir, CACHE_FILE_NAME)
        if (!file.exists()) return AdBlockerEngine.totalRuleCount()
        runCatching {
            file.bufferedReader().useLines { lines ->
                val rules = AdBlockerEngine.parseFilterLines(lines)
                AdBlockerEngine.setDynamicRules(rules)
            }
        }
        return AdBlockerEngine.totalRuleCount()
    }

    suspend fun syncFilterLists(
        context: Context,
        localHttpProxyPortProvider: () -> Int?
    ): Result<Int> = withContext(Dispatchers.IO) {
        val combinedLines = ArrayList<String>(12_000)
        val proxyPort = localHttpProxyPortProvider()
        val javaProxy = if (proxyPort != null && proxyPort > 0) {
            Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", proxyPort))
        } else {
            Proxy.NO_PROXY
        }

        var succeededSources = 0
        for (sourceUrl in filterSources) {
            runCatching {
                val conn = (URL(sourceUrl).openConnection(javaProxy) as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    setRequestProperty("User-Agent", "iBrowse-Shield/1.0")
                }
                try {
                    if (conn.responseCode in 200..299) {
                        var readBytes = 0
                        conn.inputStream.bufferedReader().useLines { lines ->
                            for (line in lines) {
                                readBytes += line.length + 1
                                if (readBytes > MAX_BYTES_PER_LIST) break
                                val trimmed = line.trim()
                                if (trimmed.isNotEmpty() && !trimmed.startsWith("!") && !trimmed.startsWith("[")) {
                                    combinedLines.add(trimmed)
                                }
                            }
                        }
                        succeededSources++
                    }
                } finally {
                    conn.disconnect()
                }
            }
        }

        if (succeededSources == 0 || combinedLines.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Could not download filter lists"))
        }

        val parsed = AdBlockerEngine.parseFilterLines(combinedLines.asSequence())
        AdBlockerEngine.setDynamicRules(parsed)

        runCatching {
            val file = File(context.filesDir, CACHE_FILE_NAME)
            file.bufferedWriter().use { out ->
                parsed.exceptionDomains.forEach { domain ->
                    out.append("@@||").append(domain).append("^\n")
                }
                parsed.blockedDomains.forEach { domain ->
                    out.append("||").append(domain).append("^\n")
                }
                parsed.cosmeticSelectors.forEach { sel ->
                    out.append("##").append(sel).append('\n')
                }
            }
        }

        Result.success(AdBlockerEngine.totalRuleCount())
    }
}
