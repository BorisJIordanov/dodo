package com.dodo.driver

import java.net.URI
import java.net.URISyntaxException

sealed interface Address {
    data class Good(val url: String) : Address
    data object Wrong : Address
    /** A password would travel unprotected over the internet. */
    data object NeedsHttps : Address
}

/** Accepts what people type: with or without https, and with a page at the end. */
fun readAddress(typed: String): Address {
    val text = typed.trim()
    val uri = try {
        URI(if ("://" in text) text else "https://$text")
    } catch (_: URISyntaxException) {
        return Address.Wrong
    }
    val host = uri.host ?: return Address.Wrong
    val isHome = isHomeNetwork(host)
    val scheme = if ("://" in text) uri.scheme.lowercase() else if (isHome) "http" else "https"
    if (scheme != "http" && scheme != "https") return Address.Wrong
    if (scheme == "http" && !isHome) return Address.NeedsHttps
    val port = if (uri.port == -1) "" else ":${uri.port}"
    return Address.Good("$scheme://$host$port")
}

private fun isHomeNetwork(host: String): Boolean =
    host == "localhost" || host.endsWith(".local") ||
        Regex("""(127|10)(\.\d{1,3}){3}|192\.168(\.\d{1,3}){2}|172\.(1[6-9]|2\d|3[01])(\.\d{1,3}){2}""").matches(host)
