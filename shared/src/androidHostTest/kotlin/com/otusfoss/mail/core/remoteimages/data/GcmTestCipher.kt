package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.storage.KeyLife
import com.otusfoss.core.storage.MarkingTextCipher
import com.otusfoss.core.storage.TextCipher
import com.otusfoss.core.storage.isSealedBytes
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Seals bytes in the layout of Android's storage cipher, without the Keystore: the `OSB` header with
 * format 1, a 12-byte nonce, then AES-GCM ciphertext and tag, with `FF`, the header, and the context
 * as associated data. A test sees that nothing of an image stays readable and that a changed or
 * moved file does not open. Text it only marks.
 */
internal class GcmTestCipher : TextCipher {
    private val marking = MarkingTextCipher()
    private val key = SecretKeySpec(ByteArray(KEY_BYTES) { it.toByte() }, "AES")
    override val keyLife: KeyLife = KeyLife.Kept

    override fun seal(
        text: String,
        context: String,
    ): String = marking.seal(text, context)

    override fun open(
        sealed: String,
        context: String,
    ): String? = marking.open(sealed, context)

    override fun sealBytes(
        bytes: ByteArray,
        context: String,
    ): ByteArray {
        val nonce = ByteArray(NONCE_BYTES).also(SecureRandom()::nextBytes)
        return HEADER + nonce + cipher(Cipher.ENCRYPT_MODE, nonce, context).doFinal(bytes)
    }

    override fun openBytes(
        sealed: ByteArray,
        context: String,
    ): ByteArray? =
        try {
            if (sealed.size >= PREFIX + TAG_BYTES && sealed.copyOf(HEADER.size).contentEquals(HEADER)) {
                cipher(Cipher.DECRYPT_MODE, sealed.copyOfRange(HEADER.size, PREFIX), context).doFinal(
                    sealed,
                    PREFIX,
                    sealed.size - PREFIX,
                )
            } else {
                null
            }
        } catch (_: GeneralSecurityException) {
            null
        }

    private fun cipher(
        mode: Int,
        nonce: ByteArray,
        context: String,
    ): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(TAG_BYTES * 8, nonce))
            updateAAD(byteArrayOf(-1) + HEADER + context.encodeToByteArray())
        }

    companion object {
        private const val KEY_BYTES = 32
        const val NONCE_BYTES = 12
        const val TAG_BYTES = 16
        val HEADER = byteArrayOf(0x4F, 0x53, 0x42, 1)
        val PREFIX = HEADER.size + NONCE_BYTES

        init {
            check(isSealedBytes(HEADER))
        }
    }
}
