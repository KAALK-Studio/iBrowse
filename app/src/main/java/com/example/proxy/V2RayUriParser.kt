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
    val network: String = "tcp",
    val security: String = "none"
)

object V2RayUriParser {

    fun parse(rawUri: String): ParsedV2RayEndpoint? {
        val trimmed = rawUri.trim()
        if (trimmed.isEmpty()) return null
        return when {
            trimmed.startsWith("vmess://", ignoreCase = true) -> parseVmess(trimmed)
            trimmed.startsWith("vless://", ignoreCase = true) ||
                trimmed.startsWith("trojan://", ignoreCase = true) ||
                trimmed.startsWith("ss://", ignoreCase = true) -> parseStandardUri(trimmed)
            else -> null
        }
    }

    private fun parseVmess(uriStr: String): ParsedV2RayEndpoint? {
        return runCatching {
            val payload = uriStr.substringAfter("://").trim()
            val decodedBytes = Base64.decode(payload, Base64.DEFAULT)
            val json = JSONObject(String(decodedBytes, StandardCharsets.UTF_8))
            val host = json.optString("add").trim()
            val port = json.optInt("port", json.optString("port").toIntOrNull() ?: 443)
            if (host.isBlank() || port !in 1..65535) return null
            ParsedV2RayEndpoint(
                scheme = "VMess",
                remark = json.optString("ps").ifBlank { host },
                host = host,
                port = port,
                network = json.optString("net").ifBlank { "tcp" },
                security = json.optString("tls").ifBlank { "none" }
            )
        }.getOrNull()
    }

    private fun parseStandardUri(uriStr: String): ParsedV2RayEndpoint? {
        return runCatching {
            val uri = URI(uriStr)
            val scheme = uri.scheme?.uppercase() ?: return null
            val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
            val port = if (uri.port > 0) uri.port else 443
            val fragment = uri.rawFragment?.let {
                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
            }.orEmpty()
            val queryParams = parseQuery(uri.rawQuery.orEmpty())
            ParsedV2RayEndpoint(
                scheme = scheme,
                remark = fragment.ifBlank { host },
                host = host,
                port = port,
                network = queryParams["type"] ?: "tcp",
                security = queryParams["security"] ?: "tls"
            )
        }.getOrNull()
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
