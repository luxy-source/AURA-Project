package com.example.data.remote

/**
 * Sanitizes logs and user-facing diagnostic messages so signed googlevideo URLs,
 * signature/n/pot query parameters, authentication cookies, Authorization headers,
 * and PO-token values are never printed to Logcat or displayed in UI.
 */
object InnerTubeLogSanitizer {

    private val urlWithQueryRegex = Regex("""https?://[^\s"'<>]+""")
    private val sensitiveQueryKeyRegex = Regex(
        """(?i)\b(sig|signature|lsig|n|pot|po_token|po-token|potoken|visitor_data|sapisid|hsid|ssid|sid|apisid|auth|token|cookie|set-cookie|key|ei|sparams)=([^&\s;"']+)""",
    )
    private val bearerRegex = Regex("""(?i)\b(Bearer|SAPISIDHASH)\s+[A-Za-z0-9._\-:/+=]+""")
    private val cookieHeaderRegex = Regex("""(?i)\b(Cookie|Set-Cookie|Authorization|X-Goog-Visitor-Id)\s*[:=]\s*[^\r\n]+""")
    private val poTokenFieldRegex = Regex("""(?i)\b(poToken|po_token|po-token|playerRequestToken|streamingDataToken|visitorData|visitor_data)\s*[:=]\s*[^\s,)}\]]+""")

    fun sanitize(raw: String?, maxLength: Int = 320): String {
        if (raw.isNullOrBlank()) return ""
        var text = raw
        text = cookieHeaderRegex.replace(text) { match ->
            "${match.groupValues[1]}: [REDACTED]"
        }
        text = bearerRegex.replace(text) { match ->
            "${match.groupValues[1]} [REDACTED]"
        }
        text = poTokenFieldRegex.replace(text) { match ->
            "${match.groupValues[1]}=[REDACTED]"
        }
        text = urlWithQueryRegex.replace(text) { match ->
            redactUrl(match.value)
        }
        text = sensitiveQueryKeyRegex.replace(text) { match ->
            "${match.groupValues[1]}=[REDACTED]"
        }
        val compact = text.replace(Regex("""\s+"""), " ").trim()
        return if (compact.length > maxLength) compact.take(maxLength) + "…" else compact
    }

    /**
     * Keeps only scheme + host + first path segment so googlevideo signed paths/queries never leak.
     */
    fun redactUrl(url: String): String {
        val schemeIdx = url.indexOf("://")
        if (schemeIdx < 0) return "[REDACTED_URL]"
        val afterScheme = schemeIdx + 3
        val pathStart = url.indexOf('/', startIndex = afterScheme)
        val queryStart = url.indexOf('?', startIndex = afterScheme)
        val hostEnd = when {
            pathStart >= 0 && queryStart >= 0 -> minOf(pathStart, queryStart)
            pathStart >= 0 -> pathStart
            queryStart >= 0 -> queryStart
            else -> url.length
        }
        val host = url.substring(0, hostEnd)
        return "$host/[REDACTED]"
    }
}
