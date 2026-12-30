package com.otusfoss.mail.core.relay.data

import kotlinx.io.IOException

/** Bytes that are not the HTTP/1.1 this code speaks, or that break one of its size limits. */
internal class MalformedHttp(
    message: String,
) : IOException(message)

/**
 * The start line and header fields of an HTTP/1.1 message, which took [byteCount] bytes with their
 * line ends. Header names compare without case.
 */
internal class HttpHead(
    val startLine: String,
    val headers: List<Pair<String, String>>,
    val byteCount: Int,
) {
    /** The status code of an answer's start line. */
    val status: Int get() = statusCode(startLine)

    fun values(name: String): List<String> =
        headers.filter { it.first.equals(name, ignoreCase = true) }.map { it.second }

    fun value(name: String): String? = values(name).singleOrNull()
}

/** A CONNECT request's target: a DNS name or IP literal, and a port. */
internal data class ConnectTarget(
    val host: String,
    val port: Int,
) {
    /** The authority as CONNECT and `Host` carry it, with brackets around an IPv6 literal. */
    val authority: String get() = if (':' in host) "[$host]:$port" else "$host:$port"
}

/** `name: value` with a token name, no space before the colon, and the value's outer spaces trimmed. */
internal fun headerField(line: String): Pair<String, String> {
    val colon = line.indexOf(':')
    if (colon <= 0) throw MalformedHttp("a header line has no name")
    val name = line.substring(0, colon)
    if (!name.all(::isTokenChar)) throw MalformedHttp("a header name is not a token")
    return name to line.substring(colon + 1).trim(' ', '\t')
}

/** The status code of an `HTTP/1.1 <code> <reason>` line. Any other version is refused. */
internal fun statusCode(statusLine: String): Int {
    if (!statusLine.startsWith(HTTP_VERSION_PREFIX)) throw MalformedHttp("the answer is not HTTP/1.1")
    val code = statusLine.substring(HTTP_VERSION_PREFIX.length).substringBefore(' ')
    val valid = code.length == STATUS_DIGITS && code.all(Char::isDigit) && code.first() != '0'
    if (!valid) throw MalformedHttp("the status code is not three digits")
    return code.toInt()
}

/** The target of `CONNECT <authority> HTTP/1.1`, or null when the line is anything else. */
internal fun connectTarget(requestLine: String): ConnectTarget? {
    val parts = requestLine.split(' ')
    if (parts.size != REQUEST_LINE_PARTS || parts[0] != "CONNECT" || parts[2] != "HTTP/1.1") return null
    return authority(parts[1])
}

/** `host:port` with a valid DNS name, IPv4 literal, or bracketed IPv6 literal, and a port of 1 to 65535. */
internal fun authority(text: String): ConnectTarget? {
    val portStart = text.lastIndexOf(':')
    val port =
        text
            .substring(portStart + 1)
            .takeIf { portStart > 0 && it.length in 1..PORT_DIGITS && it.all(Char::isDigit) }
            ?.toInt() ?: return null
    val rawHost = text.substring(0, portStart)
    val bracketed = rawHost.startsWith('[') && rawHost.endsWith(']')
    val host = if (bracketed) rawHost.drop(1).dropLast(1) else rawHost
    val validHost = if (rawHost.startsWith('[')) bracketed && isIpv6Literal(host) else isHostName(host)
    return ConnectTarget(host.lowercase(), port).takeIf { validHost && port in 1..MAX_PORT }
}

/** A DNS name or IPv4 literal: dot-separated labels of letters, digits, `-` and `_`, 253 characters at most. */
internal fun isHostName(host: String): Boolean =
    host.length in 1..MAX_HOST_LENGTH &&
        host.split('.').all { label ->
            label.length in 1..MAX_LABEL_LENGTH &&
                label.all { (it.isLetterOrDigit() && it.code < ASCII_LIMIT) || it == '-' || it == '_' } &&
                !label.startsWith('-') &&
                !label.endsWith('-')
        }

internal fun isIpv6Literal(host: String): Boolean =
    host.length in 2..MAX_IPV6_LENGTH && ':' in host && host.all { it in IPV6_CHARS }

private fun isTokenChar(char: Char): Boolean =
    char.code < ASCII_LIMIT && (char.isLetterOrDigit() || char in TOKEN_SYMBOLS)

private const val HTTP_VERSION_PREFIX = "HTTP/1.1 "
private const val STATUS_DIGITS = 3
private const val REQUEST_LINE_PARTS = 3
private const val PORT_DIGITS = 5
private const val MAX_PORT = 65_535
private const val MAX_HOST_LENGTH = 253
private const val MAX_LABEL_LENGTH = 63
private const val MAX_IPV6_LENGTH = 45
private const val ASCII_LIMIT = 0x80
private const val TOKEN_SYMBOLS = "!#$%&'*+-.^_`|~"
private const val IPV6_CHARS = "0123456789abcdefABCDEF:."
