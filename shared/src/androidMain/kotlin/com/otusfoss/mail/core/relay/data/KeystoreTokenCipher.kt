package com.otusfoss.mail.core.relay.data

import java.io.IOException
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.UnrecoverableEntryException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.io.encoding.Base64

/** Seals the relay token; a boundary so storage tests run without a device Keystore. */
internal interface TokenCipher {
    /** [value] sealed for [context], or null when the platform's key refused. */
    fun seal(
        value: String,
        context: String,
    ): String?

    /** The value in [sealed], or null when it does not open, or was sealed for another context. */
    fun open(
        sealed: String,
        context: String,
    ): String?
}

/**
 * AES-256-GCM with a key from [keys], which in production never leaves the Android Keystore, the
 * way core's login store seals passwords. Each value gets a fresh IV the provider chooses, and its
 * context, the relay's origin, as associated data, so a token opens only for its own relay. When
 * the Keystore says the key is lost for good, sealing makes a new key once; what the lost key
 * sealed stays unreadable.
 */
internal class KeystoreTokenCipher(
    private val keys: TokenKeys,
) : TokenCipher {
    @Volatile private var key: SecretKey? = null

    override fun seal(
        value: String,
        context: String,
    ): String? =
        try {
            sealed(value, context)
        } catch (_: InvalidKeyException) {
            sealedWithNewKey(value, context)
        } catch (_: UnrecoverableEntryException) {
            sealedWithNewKey(value, context)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            // AndroidKeyStore reports some failures as ProviderException and other unchecked errors.
            null
        }

    /** Replaces a key the Keystore can no longer use, such as one invalidated with the lock screen. */
    private fun sealedWithNewKey(
        value: String,
        context: String,
    ): String? =
        unlessRefused {
            synchronized(this) {
                keys.forget()
                key = null
            }
            sealed(value, context)
        }

    private fun sealed(
        value: String,
        context: String,
    ): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(context.encodeToByteArray())
        val sealed = cipher.doFinal(value.encodeToByteArray())
        return Base64.encode(cipher.iv) + SEPARATOR + Base64.encode(sealed)
    }

    override fun open(
        sealed: String,
        context: String,
    ): String? {
        val parts = sealed.split(SEPARATOR)
        if (parts.size != 2) return null
        return unlessRefused {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, Base64.decode(parts[0])))
            cipher.updateAAD(context.encodeToByteArray())
            cipher.doFinal(Base64.decode(parts[1])).decodeToString()
        }
    }

    /** Synchronized so that two first uses cannot both generate, and replace, the key. */
    private fun key(): SecretKey = key ?: synchronized(this) { key ?: keys.key().also { key = it } }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val SEPARATOR = ":"
    }
}

/** The result of [work], or null for each way the Keystore and a damaged value fail. */
private fun <T> unlessRefused(work: () -> T): T? =
    try {
        work()
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        // ProviderException from the Keystore, or text that is not Base64 and an IV of the wrong length.
        null
    }
