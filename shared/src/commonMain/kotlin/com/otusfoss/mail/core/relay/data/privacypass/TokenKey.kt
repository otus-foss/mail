package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.data.crypto.RsaPublicKey
import com.otusfoss.mail.core.relay.data.crypto.pssPublicKeyOf
import com.otusfoss.mail.core.relay.data.crypto.sha256

/**
 * One of an issuer's token type 2 keys: the DER SubjectPublicKeyInfo [spki] it publishes and the
 * RSA key inside. Its [id] is the SHA-256 digest of [spki] (RFC 9578, 6.5).
 */
internal class TokenKey private constructor(
    val spki: ByteArray,
    val rsa: RsaPublicKey,
) {
    val id: ByteArray = sha256(spki)

    /** The id as stored with this key's pooled tokens. */
    val idText: String = id.toHexString()

    /** The last byte of [id], the only part a token request names, so the issuer cannot tell clients apart by it. */
    val truncatedId: Byte get() = id.last()

    companion object {
        /**
         * The key [spki] holds when it is an RSASSA-PSS SHA-384 key with an odd modulus of 2048
         * bits and exponent 65537; null otherwise.
         */
        fun of(spki: ByteArray): TokenKey? =
            pssPublicKeyOf(spki)
                ?.takeIf { it.bits == KEY_BITS && it.modulus.last().toInt() and 1 == 1 }
                ?.takeIf { it.exponent.contentEquals(PUBLIC_EXPONENT) }
                ?.let { TokenKey(spki.copyOf(), it) }

        private const val KEY_BITS = 2048
        private val PUBLIC_EXPONENT = byteArrayOf(0x01, 0x00, 0x01)
    }
}
