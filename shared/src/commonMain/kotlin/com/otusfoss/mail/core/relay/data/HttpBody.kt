package com.otusfoss.mail.core.relay.data

import kotlinx.io.Buffer
import kotlinx.io.readByteArray

/**
 * Reads one response of at most [maxBytes], head included, to a request with [method]: a body sized
 * by `Content-Length`, chunked, or running to the close. Anything ambiguous, such as two different
 * lengths, a length together with chunks, or another transfer coding, fails with [MalformedHttp].
 */
internal suspend fun ByteReader.readResponse(
    method: String,
    maxBytes: Int,
): RelayResponse {
    val head = readFinalHead(minOf(maxBytes, MAX_HEAD_BYTES))
    val status = head.status
    val budget = maxBytes - head.byteCount
    val body =
        when {
            method == "HEAD" || status == NO_CONTENT || status == NOT_MODIFIED -> ByteArray(0)
            head.values("Transfer-Encoding").isNotEmpty() -> readChunked(head, budget)
            head.values("Content-Length").isNotEmpty() -> readExactly(contentLength(head, budget))
            else -> readToEnd(budget)
        }
    return RelayResponse(status, head.headers, body)
}

/**
 * The head of the final answer, past any interim ones, which a server may send unasked (RFC 9110,
 * section 15.2). All of them together hold at most [maxBytes], which the head's byte count covers.
 */
internal suspend fun ByteReader.readFinalHead(maxBytes: Int): HttpHead {
    var skipped = 0
    while (true) {
        val head = readHead(maxBytes - skipped)
        if (head.status >= MIN_FINAL_STATUS) {
            return HttpHead(head.startLine, head.headers, head.byteCount + skipped)
        }
        if (head.status == SWITCHING_PROTOCOLS) throw MalformedHttp("a switch of protocol nobody asked for")
        skipped += head.byteCount
    }
}

private fun contentLength(
    head: HttpHead,
    budget: Int,
): Int {
    val length =
        head
            .values("Content-Length")
            .flatMap { it.split(',') }
            .map { it.trim() }
            .distinct()
            .singleOrNull()
            ?.takeIf { it.length in 1..MAX_LENGTH_DIGITS && it.all(Char::isDigit) }
            ?.toLong() ?: throw MalformedHttp("Content-Length is not one number")
    if (length > budget) throw MalformedHttp("the body is larger than the limit")
    return length.toInt()
}

/** Chunks with their size lines, line ends, and trailers, all counted against [budget]. */
private suspend fun ByteReader.readChunked(
    head: HttpHead,
    budget: Int,
): ByteArray {
    checkChunkedFraming(head)
    val left = Budget(budget.toLong())
    val body = Buffer()
    while (true) {
        val size = chunkSize(budgetedLine(left))
        if (size == 0) break
        left.spend(size.toLong())
        body.write(readExactly(size))
        if (budgetedLine(left).isNotEmpty()) throw MalformedHttp("a chunk does not end in CRLF")
    }
    skipTrailers(left)
    return body.readByteArray()
}

/** What is left of a response's byte limit. */
private class Budget(
    var bytes: Long,
) {
    fun spend(count: Long) {
        bytes -= count
        if (bytes < 0) throw MalformedHttp("the answer is larger than the limit")
    }
}

/** One line of at most [MAX_CHUNK_LINE_BYTES], spent from [left] with its CRLF. */
private suspend fun ByteReader.budgetedLine(left: Budget): String {
    val limit = minOf(MAX_CHUNK_LINE_BYTES.toLong(), left.bytes - CRLF_BYTES).coerceAtLeast(0)
    val line = readLine(limit.toInt())
    left.spend(line.length.toLong() + CRLF_BYTES)
    return line
}

private fun checkChunkedFraming(head: HttpHead) {
    val codings = head.values("Transfer-Encoding").flatMap { it.split(',') }.map { it.trim().lowercase() }
    if (codings != listOf("chunked")) throw MalformedHttp("a transfer coding other than chunked")
    if (head.values("Content-Length").isNotEmpty()) throw MalformedHttp("both Content-Length and chunked")
}

/** The size on a chunk's first line, without its extensions. */
private fun chunkSize(line: String): Int =
    line
        .substringBefore(';')
        .trim()
        .takeIf { it.length in 1..MAX_CHUNK_SIZE_DIGITS && it.all(::isHexDigit) }
        ?.toInt(radix = HEX) ?: throw MalformedHttp("a chunk size is not hexadecimal")

private fun isHexDigit(char: Char): Boolean = char.isDigit() || char.lowercaseChar() in 'a'..'f'

/** Reads the trailer fields after the last chunk, which carry nothing this client uses. */
private suspend fun ByteReader.skipTrailers(left: Budget) {
    while (true) {
        if (budgetedLine(left).isEmpty()) return
    }
}

private suspend fun ByteReader.readToEnd(budget: Int): ByteArray {
    val chunk = ByteArray(READ_CHUNK_BYTES)
    val body = Buffer()
    while (true) {
        val count = read(chunk)
        if (count < 0) return body.readByteArray()
        if (count > budget - body.size) throw MalformedHttp("the body is larger than the limit")
        body.write(chunk, startIndex = 0, endIndex = count)
    }
}

private const val MAX_HEAD_BYTES = 16 * 1024
private const val SWITCHING_PROTOCOLS = 101
private const val MIN_FINAL_STATUS = 200
private const val NO_CONTENT = 204
private const val NOT_MODIFIED = 304
private const val MAX_LENGTH_DIGITS = 10
private const val MAX_CHUNK_LINE_BYTES = 1024
private const val MAX_CHUNK_SIZE_DIGITS = 7
private const val HEX = 16
private const val CRLF_BYTES = 2
private const val READ_CHUNK_BYTES = 8 * 1024
