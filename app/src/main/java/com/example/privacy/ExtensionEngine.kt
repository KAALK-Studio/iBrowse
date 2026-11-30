package com.example.privacy

import android.net.Uri
import com.example.model.BrowserExtension
import org.json.JSONObject

object ExtensionEngine {

    fun matchesUrl(pattern: String, url: String): Boolean {
        val cleanPattern = pattern.trim().lowercase()
        if (cleanPattern.isEmpty() || cleanPattern == "*" || cleanPattern == "*://*/*") return true
        val host = runCatching { Uri.parse(url).host?.lowercase().orEmpty() }.getOrDefault("")
        if (host.isEmpty()) return false
        val normalizedHost = host.removePrefix("www.")
        val target = cleanPattern
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("*://")
            .substringBefore("/")
            .removePrefix("*.")
            .removePrefix("www.")
        if (target.isEmpty() || target == "*") return true
        return normalizedHost == target || normalizedHost.endsWith(".$target")
    }

    fun buildInjectionScript(extensions: List<BrowserExtension>, url: String): String? {
        val active = extensions.filter { it.enabled && matchesUrl(it.matchPattern, url) }
        if (active.isEmpty()) return null

        val sb = StringBuilder()
        sb.append("(function(){")
        active.forEach { ext ->
            if (ext.cssCode.isNotBlank()) {
                val safeId = JSONObject.quote("ibrowse_ext_${ext.id}")
                val safeCss = JSONObject.quote(ext.cssCode)
                sb.append(
                    """
                    try {
                      var sid = $safeId;
                      if (!document.getElementById(sid)) {
                        var st = document.createElement('style');
                        st.id = sid;
                        st.textContent = $safeCss;
                        (document.head || document.documentElement).appendChild(st);
                      }
                    } catch(e){}
                    """.trimIndent()
                )
            }
            if (ext.jsCode.isNotBlank()) {
                sb.append("\ntry{\n").append(ext.jsCode).append("\n}catch(e){}\n")
            }
        }
        sb.append("})();")
        return sb.toString()
    }
}
