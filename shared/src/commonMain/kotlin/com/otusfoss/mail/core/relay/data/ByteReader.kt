package com.otusfoss.mail.core.relay.data

/**
 * Reads from [source], which fills a buffer and returns the count or -1 at the end, and keeps what it
 * read past a line for the next call. Lines end in CRLF; a bare LF, a control character, or a byte
 * outside ASCII fails with [MalformedHttp], so a header can neither be split nor smuggled.
 */
internal class ByteReader(
    private val source: suspend (ByteArray) -> Int,
) {
    private val buffer = ByteArray(BUFFER_BYTES)
    private var start = 0
    private var end = 0

    /** Reads into [into], first what is buffered, and returns the count or -1 at the end. */
    suspend fun read(into: ByteArray): Int {
        if (start == end && !fill()) return -1
        val count = minOf(into.size, end - start)
        buffer.copyInto(into, destinationOffset = 0, startIndex = start, endIndex = start + count)
        start += count
        return count
    }

    /** Reads exactly [count] bytes, or fails with [MalformedHttp] when the stream ends first. */
    suspend fun readExactly(count: Int): ByteArray {
        val bytes = ByteArray(count)
        var filled = 0
        while (filled < count) {
            if (start == end && !fill()) throw MalformedHttp("the stream ended inside a body")
            val chunk = minOf(count - filled, end - start)
            buffer.copyInto(bytes, destinationOffset = filled, startIndex = start, endIndex = start + chunk)
            start += chunk
            filled += chunk
        }
        return bytes
    }

    /** One line without its CRLF. Fails when it is longer than [maxBytes] or the stream ends first. */
    suspend fun readLine(maxBytes: Int): String {
        val line = StringBuilder()
        while (true) {
            val byte = nextByte()
            if (byte == CR) {
                expectLineFeed()
                return line.toString()
            }
            if (byte != TAB && byte !in PRINTABLE) throw MalformedHttp("a line holds a control or non-ASCII byte")
            line.append(byte.toChar())
            if (line.length >= maxBytes) throw MalformedHttp("a line is longer than $maxBytes bytes")
        }
    }

    /**
     * One HTTP head: the start line and the header lines up to the blank line, at most [maxBytes]
     * together with their line ends. Obsolete line folding is refused.
     */
    suspend fun readHead(maxBytes: Int): HttpHead {
        val startLine = readLine(maxBytes)
        var budget = maxBytes - startLine.length - CRLF_BYTES
        val headers =
            buildList {
                while (true) {
                    if (budget <= 0) throw MalformedHttp("the head is longer than $maxBytes bytes")
                    val line = readLine(budget)
                    budget -= line.length + CRLF_BYTES
                    if (line.isEmpty()) break
                    add(headerField(line))
                }
            }
        if (budget < 0) throw MalformedHttp("the head is longer than $maxBytes bytes")
        return HttpHead(startLine, headers, byteCount = maxBytes - budget)
    }

    private suspend fun expectLineFeed() {
        if (nextByte() != LF) throw MalformedHttp("a bare CR ends a line")
    }

    private suspend fun nextByte(): Int {
        if (start == end && !fill()) throw MalformedHttp("the stream ended inside a line")
        return buffer[start++].toInt() and BYTE_MASK
    }

    private suspend fun fill(): Boolean {
        val count = source(buffer)
        if (count <= 0) return false
        start = 0
        end = count
        return true
    }

    private companion object {
        const val BUFFER_BYTES = 8 * 1024
        const val BYTE_MASK = 0xff
        const val CR = 0x0d
        const val LF = 0x0a
        const val TAB = 0x09
        const val CRLF_BYTES = 2
        val PRINTABLE = 0x20..0x7e
    }
}
