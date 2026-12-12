package io.github.h7night.screentime.data

import java.net.URI

internal data class WebDavTarget(val host: String, val port: Int)

/** Validates a WebDAV base URL and returns the host and port used for reachability checks. */
internal fun webDavTarget(endpoint: String): WebDavTarget {
    val uri = runCatching { URI(endpoint.trim()) }.getOrNull()
    require(uri != null && uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() &&
        uri.userInfo == null && uri.query == null && uri.fragment == null) {
        "A clean HTTPS WebDAV URL is required"
    }
    val port = if (uri.port == -1) 443 else uri.port
    require(port in 1..65535) { "Invalid WebDAV port" }
    return WebDavTarget(uri.host, port)
}

internal fun webDavBase(endpoint: String): String {
    webDavTarget(endpoint)
    return endpoint.trim().trimEnd('/')
}

internal val IntervalChoices = listOf(15, 30, 60, 120)

/** Keeps a stored interval on the closest value offered by the settings screen. */
internal fun normalizeInterval(minutes: Int): Int = IntervalChoices.minBy { kotlin.math.abs(it - minutes) }
