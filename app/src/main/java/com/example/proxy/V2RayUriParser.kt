package com.example.proxy

import android.util.Base64
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class ParsedV2RayEndpoint(
    val scheme: String,
    val remark: String,
    val host: String,
    val port: Int,
    val idOrPassword: String = "",
    val network: String = "tcp",
    val security: String = "none",
    val sni: String = "",
    val wsHost: String = "",
    val wsPath: String = "/",
    val alpn: List<String> = emptyList(),
    val allowInsecure: Boolean = false,
    val flow: String = "",
    val ssMethod: String = "",
    val vmessCipher: String = "auto",
    val vmessAlterId: Int = 0
)

object V2RayUriParser {

    fun parse(rawUri: String): ParsedV2RayEndpoint? {
        val trimmed = rawUri.trim()
        if (trimmed.isEmpty()) return null
        return when {
            trimmed.startsWith("vmess://", ignoreCase = true) -> parseVmess(trimmed)
            trimmed.startsWith("ss://", ignoreCase = true) -> parseShadowsocks(trimmed)
            trimmed.startsWith("vless://", ignoreCase = true) ||
                trimmed.startsWith("trojan://", ignoreCase = true) -> parseStandardUri(trimmed)
            else -> null
        }
    }

    private fun parseVmess(uriStr: String): ParsedV2RayEndpoint? {
        return runCatching {
            val payload = uriStr.substringAfter("://").trim()
            val decodedBytes = decodeBase64Flexible(payload) ?: return null
            val json = JSONObject(String(decodedBytes, StandardCharsets.UTF_8))
            val host = json.optString("add").trim()
            val port = json.optInt("port", json.optString("port").toIntOrNull() ?: 443)
            val id = json.optString("id").trim()
            if (host.isBlank() || port !in 1..65535 || id.isBlank()) return null

            val rawNet = json.optString("net").ifBlank { "tcp" }.lowercase()
            val rawTls = json.optString("tls").ifBlank { "none" }.lowercase()
            val sni = json.optString("sni").ifBlank { json.optString("host") }.trim()
            val wsHost = json.optString("host").trim()
            val wsPath = json.optString("path").ifBlank { "/" }
            val alpn = json.optString("alpn")
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val scy = json.optString("scy").ifBlank { "auto" }.lowercase()
            val aid = json.optInt("aid", json.optString("aid").toIntOrNull() ?: 0)

            ParsedV2RayEndpoint(
                scheme = "VMess",
                remark = json.optString("ps").ifBlank { host },
                host = host,
                port = port,
                idOrPassword = id,
                network = rawNet,
                security = if (rawTls == "tls") "tls" else "none",
                sni = sni,
                wsHost = wsHost,
                wsPath = if (wsPath.startsWith("/")) wsPath else "/$wsPath",
                alpn = alpn,
                allowInsecure = json.optBoolean("allowInsecure", false) || json.optInt("insecure", 0) == 1,
                vmessCipher = scy,
                vmessAlterId = aid
            )
        }.getOrNull()
    }

    private fun parseStandardUri(uriStr: String): ParsedV2RayEndpoint? {
        return runCatching {
            val uri = URI(uriStr)
            val scheme = uri.scheme?.uppercase() ?: return null
            val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
            val port = if (uri.port > 0) uri.port else 443
            val userInfo = uri.rawUserInfo?.let {
                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
            }.orEmpty()
            val fragment = uri.rawFragment?.let {
                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
            }.orEmpty()
            val queryParams = parseQuery(uri.rawQuery.orEmpty())
            val network = (queryParams["type"] ?: "tcp").lowercase()
            val defaultSecurity = if (scheme == "TROJAN" && port == 443) "tls" else "none"
            val security = (queryParams["security"] ?: defaultSecurity).lowercase()
            val rawPath = queryParams["path"]?.let {
                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
            } ?: "/"
            val wsHost = queryParams["host"]?.let {
                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
            }.orEmpty()
            val sni = queryParams["sni"]?.let {
                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
            }.orEmpty()
            val alpn = queryParams["alpn"]?.let {
                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
            }?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
            val allowInsecure = queryParams["allowInsecure"] == "1" ||
                queryParams["allowInsecure"].equals("true", ignoreCase = true) ||
                queryParams["insecure"] == "1"
            val flow = queryParams["flow"].orEmpty()

            ParsedV2RayEndpoint(
                scheme = scheme,
                remark = fragment.ifBlank { host },
                host = host,
                port = port,
                idOrPassword = userInfo,
                network = network,
                security = security,
                sni = sni.ifBlank { wsHost },
                wsHost = wsHost.ifBlank { sni },
                wsPath = if (rawPath.startsWith("/")) rawPath else "/$rawPath",
                alpn = alpn,
                allowInsecure = allowInsecure,
                flow = flow
            )
        }.getOrNull()
    }

    private fun parseShadowsocks(uriStr: String): ParsedV2RayEndpoint? {
        return runCatching {
            val withoutScheme = uriStr.substringAfter("://")
            val fragmentRaw = withoutScheme.substringAfter("#", "")
            val remark = if (fragmentRaw.isNotEmpty()) {
                runCatching { URLDecoder.decode(fragmentRaw, "UTF-8") }.getOrDefault(fragmentRaw)
            } else ""
            val mainPart = withoutScheme.substringBefore("#").substringBefore("?")

            val userInfoPart: String
            val hostPortPart: String
            if (mainPart.contains("@")) {
                userInfoPart = mainPart.substringBefore("@")
                hostPortPart = mainPart.substringAfter("@")
            } else {
                val decodedAll = decodeBase64Flexible(mainPart)?.let {
                    String(it, StandardCharsets.UTF_8)
                } ?: return null
                if (!decodedAll.contains("@")) return null
                userInfoPart = decodedAll.substringBefore("@")
                hostPortPart = decodedAll.substringAfter("@")
            }

            val decodedCreds = if (userInfoPart.contains(":")) {
                userInfoPart
            } else {
                decodeBase64Flexible(userInfoPart)?.let { String(it, StandardCharsets.UTF_8) } ?: userInfoPart
            }
            val method = decodedCreds.substringBefore(":").trim().lowercase()
            val password = decodedCreds.substringAfter(":", "")
            if (method.isBlank() || password.isBlank()) return null

            val host: String
            val portStr: String
            if (hostPortPart.startsWith("[")) {
                val closeIdx = hostPortPart.indexOf(']')
                if (closeIdx <= 0) return null
                host = hostPortPart.substring(1, closeIdx)
                portStr = hostPortPart.substring(closeIdx + 1).removePrefix(":")
            } else {
                host = hostPortPart.substringBeforeLast(":")
                portStr = hostPortPart.substringAfterLast(":", "8388")
            }
            val port = portStr.trim().toIntOrNull() ?: return null
            if (host.isBlank() || port !in 1..65535) return null

            ParsedV2RayEndpoint(
                scheme = "SS",
                remark = remark.ifBlank { host },
                host = host.trim(),
                port = port,
                idOrPassword = password,
                network = "tcp",
                security = "none",
                ssMethod = method
            )
        }.getOrNull()
    }

    private fun decodeBase64Flexible(raw: String): ByteArray? {
        val cleaned = raw.trim().replace("-", "+").replace("_", "/")
        val padded = when (cleaned.length % 4) {
            2 -> "$cleaned=="
            3 -> "$cleaned="
            else -> cleaned
        }
        return runCatching { Base64.decode(padded, Base64.DEFAULT) }.getOrNull()
    }

    private fun parseQuery(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        return rawQuery.split("&")
            .mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null
                else part.substring(0, idx) to part.substring(idx + 1)
            }
            .toMap()
    }
}
