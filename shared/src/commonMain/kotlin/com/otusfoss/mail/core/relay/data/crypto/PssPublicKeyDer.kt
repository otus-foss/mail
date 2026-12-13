package com.otusfoss.mail.core.relay.data.crypto

/**
 * The RSA key in a DER SubjectPublicKeyInfo [spki] that uses the RSASSA-PSS object identifier with
 * SHA-384, MGF1-SHA-384, and a 48-byte salt, written exactly as RFC 9578 (section 6.5) shows; null
 * for anything else. The reader is strict: definite minimal lengths, minimal positive integers, no
 * trailing bytes, so each key has one encoding and so one key id.
 */
internal fun pssPublicKeyOf(spki: ByteArray): RsaPublicKey? =
    try {
        val outer = DerReader(spki, 0, spki.size).element(SEQUENCE).also(Element::requireEnd)
        val info = outer.reader()
        require(info.raw(SEQUENCE).contentEquals(PSS_SHA384_ALGORITHM)) { "Not the RSASSA-PSS SHA-384 algorithm" }
        val bits = info.element(BIT_STRING).also { info.requireEnd() }.reader()
        require(bits.byte() == 0) { "A key's bit string has no unused bits" }
        val rsa = bits.element(SEQUENCE).also { bits.requireEnd() }.reader()
        val modulus = rsa.integer()
        val exponent = rsa.integer().also { rsa.requireEnd() }
        RsaPublicKey(modulus, exponent)
    } catch (expected: IllegalArgumentException) {
        null
    }

/** Reads DER elements from [bytes] between [position] and [end]; malformed input throws IllegalArgumentException. */
private class DerReader(
    private val bytes: ByteArray,
    private var position: Int,
    private val end: Int,
) {
    /** A reader over the content of the next element, which must have [tag]. */
    fun element(tag: Int): Element {
        val start = position
        require(position < end && bytes[position].toInt() and BYTE == tag) { "Expected DER tag $tag" }
        position++
        val length = length()
        require(length <= end - position) { "A DER element runs past its parent" }
        val element = Element(bytes, start, position, position + length)
        position += length
        return element
    }

    /** The next element, header included, which must have [tag]. */
    fun raw(tag: Int): ByteArray = element(tag).let { bytes.copyOfRange(it.start, it.end) }

    /** The next INTEGER, which must be positive and minimally encoded, without a sign byte. */
    fun integer(): ByteArray {
        val content = element(INTEGER).content()
        require(content.isNotEmpty() && content[0] >= 0) { "A key's integers are positive" }
        require(content.size == 1 || content[0] != 0.toByte() || content[1] < 0) { "Integers are minimal" }
        return content.withoutLeadingZeros().also { require(it.isNotEmpty()) { "A key's integers are not zero" } }
    }

    fun byte(): Int {
        require(position < end) { "A DER element ended early" }
        return bytes[position++].toInt() and BYTE
    }

    fun requireEnd() = require(position == end) { "Trailing bytes in a DER element" }

    private fun length(): Int {
        val first = byte()
        if (first < LONG_FORM) return first
        val count = first - LONG_FORM
        require(count in 1..2) { "DER lengths here fit in two bytes" }
        val length = (0 until count).fold(0) { value, _ -> (value shl Byte.SIZE_BITS) or byte() }
        require(length >= LONG_FORM && length shr ((count - 1) * Byte.SIZE_BITS) != 0) { "DER lengths are minimal" }
        return length
    }
}

/** One element, from its tag at [start] to [end], with its content starting at [contentStart]. */
private class Element(
    private val bytes: ByteArray,
    val start: Int,
    private val contentStart: Int,
    val end: Int,
) {
    fun reader(): DerReader = DerReader(bytes, contentStart, end)

    fun content(): ByteArray = bytes.copyOfRange(contentStart, end)

    fun requireEnd() = require(end == bytes.size) { "Trailing bytes after the key" }
}

private const val SEQUENCE = 0x30
private const val BIT_STRING = 0x03
private const val INTEGER = 0x02
private const val LONG_FORM = 0x80
private const val BYTE = 0xFF

/**
 * The AlgorithmIdentifier RFC 9578 requires: id-RSASSA-PSS with hashAlgorithm SHA-384,
 * maskGenAlgorithm MGF1 with SHA-384, and saltLength 48.
 */
private val PSS_SHA384_ALGORITHM =
    (
        "303d06092a864886f70d01010a3030a00d300b0609608648016503040202a11a301806092a864886f70d010108300b06096086" +
            "48016503040202a203020130"
    ).hexToByteArray()
