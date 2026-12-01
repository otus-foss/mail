package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.storage.KeyLife
import com.otusfoss.core.storage.MarkingTextCipher
import com.otusfoss.core.storage.TextCipher
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Seals bytes with AES-GCM like Android's storage cipher, without the Keystore, so a test can see
 * that nothing of an image stays readable and that a changed byte does not open. Text it only marks.
 */
internal class GcmTestCipher : TextCipher {
    private val marking = MarkingTextCipher()
    private val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")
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
        val nonce = ByteArray(12).also(SecureRandom()::nextBytes)
        return nonce + cipher(Cipher.ENCRYPT_MODE, nonce, context).doFinal(bytes)
    }

    override fun openBytes(
        sealed: ByteArray,
        context: String,
    ): ByteArray? =
        try {
            cipher(Cipher.DECRYPT_MODE, sealed.copyOf(12), context).doFinal(sealed, 12, sealed.size - 12)
        } catch (_: GeneralSecurityException) {
            null
        }

    private fun cipher(
        mode: Int,
        nonce: ByteArray,
        context: String,
    ): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(128, nonce))
            updateAAD(context.encodeToByteArray())
        }
}
