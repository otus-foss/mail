package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.testing.hex
import kotlin.random.Random

/** A token key SPKI as RFC 9578 writes it, with [modulus] and [exponent] as the INTEGER contents. */
internal fun testSpki(
    modulus: ByteArray,
    exponent: ByteArray = hex("010001"),
): ByteArray {
    val rsa = der(0x30, der(0x02, modulus) + der(0x02, exponent))
    return der(0x30, TokenVectors.publicKey.copyOfRange(4, 67) + der(0x03, byteArrayOf(0) + rsa))
}

/** [magnitude] as the content of a positive DER INTEGER. */
internal fun positive(magnitude: ByteArray): ByteArray = if (magnitude[0] < 0) byteArrayOf(0) + magnitude else magnitude

/** The SPKI of a made-up 2048-bit token key, odd like every RSA modulus; only real keys can sign, but any such key reads. */
internal fun madeUpTokenKey(random: Random): ByteArray {
    val modulus = random.nextBytes(256)
    modulus[0] = (modulus[0].toInt() or 0x80).toByte()
    modulus[255] = (modulus[255].toInt() or 1).toByte()
    return testSpki(positive(modulus))
}

/** A directory of [keys], each a token key SPKI, as a relay serves it. */
internal fun directoryJson(
    keys: List<ByteArray>,
    notBefore: List<Long?> = keys.map { null },
    batchMax: Int = 100,
): String {
    val entries =
        keys.zip(notBefore).joinToString(",") { (key, start) ->
            val since = start?.let { ""","not-before":$it""" }.orEmpty()
            """{"token-type":2,"token-key":"${lenientBase64Url.encode(key)}"$since}"""
        }
    return """{"issuer-request-uri":"/token-request","token-keys":[$entries],""" +
        """"otus-batch-request-uri":"/v1/token-batch","otus-batch-max":$batchMax}"""
}

private fun der(
    tag: Int,
    content: ByteArray,
): ByteArray {
    val length =
        when {
            content.size < 0x80 -> byteArrayOf(content.size.toByte())
            content.size < 0x100 -> byteArrayOf(0x81.toByte(), content.size.toByte())
            else -> byteArrayOf(0x82.toByte(), (content.size shr 8).toByte(), content.size.toByte())
        }
    return byteArrayOf(tag.toByte()) + length + content
}
