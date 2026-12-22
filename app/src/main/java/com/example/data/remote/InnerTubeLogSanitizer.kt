package com.example.data.remote

/**
 * Sanitizes logs, client attempt outcomes, and in-app diagnostic reports so signed googlevideo URLs,
 * signature/n/pot query parameters, authentication cookies, Authorization headers, PO-token values,
 * session identifiers, and personal account details (e.g. emails) are never written to Logcat
 * or displayed in the UI.
 */
object InnerTubeLogSanitizer {

    private val urlWithQueryRegex = Regex("""https?://[^\s"'<>]+""")
    private val sensitiveQueryKeyRegex = Regex(
        """(?i)\b(sig|signature|lsig|s|sp|n|pot|po_token|po-token|potoken|visitor_data|visitordata|datasyncid|sapisid|hsid|ssid|sid|apisid|psid|auth|authuser|token|access_token|refresh_token|id_token|cookie|set-cookie|key|ei|ip|ipbits|sparams)=([^&\s;"']+)""",
    )
    private val bearerRegex = Regex("""(?i)\b(Bearer|SAPISIDHASH|OAuth)\s+[A-Za-z0-9._\-:/+=]+""")
    private val cookieHeaderRegex = Regex(
        """(?i)\b(Cookie|Set-Cookie|Authorization|X-Goog-Visitor-Id|X-Goog-AuthUser|X-Goog-PageId)\s*[:=]\s*[^\r\n]+""",
    )
    private val poTokenFieldRegex = Regex(
        """(?i)\b(poToken|po_token|po-token|potoken|playerRequestToken|streamingDataToken|visitorData|visitor_data|dataSyncId|delegatedSessionId|cookie|sapisid|authUser|accessToken|refreshToken)\s*[:=]\s*[^\s,)}\]]+""",
    )
    private val secureCookieNameRegex = Regex("""(?i)\b(__Secure-[A-Za-z0-9_-]+|__Host-[A-Za-z0-9_-]+)=([^;\s,"']+)""")
    private val emailRegex = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")

    fun sanitize(raw: String?, maxLength: Int = 320): String {
        if (raw.isNullOrBlank()) return ""
        var text = raw
        text = cookieHeaderRegex.replace(text) { match ->
            "${match.groupValues[1]}: [REDACTED]"
        }
        text = secureCookieNameRegex.replace(text) { match ->
            "${match.groupValues[1]}=[REDACTED]"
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
        text = emailRegex.replace(text, "[REDACTED_EMAIL]")
        val compact = text.replace(Regex("""\s+"""), " ").trim()
        return if (compact.length > maxLength) compact.take(maxLength) + "…" else compact
    }

    /**
     * Keeps only scheme + host + redacted marker so googlevideo signed paths/queries never leak.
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
