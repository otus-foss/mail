package com.otusfoss.mail.core.relay.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.io.encoding.Base64

/** Seals the relay token; a boundary so storage tests run without a device Keystore. */
internal interface TokenCipher {
    /** [value] sealed, or null when the platform's key refused. */
    fun seal(value: String): String?

    /** The value in [sealed], or null when it does not open. */
    fun open(sealed: String): String?
}

/**
 * AES-256-GCM with a key that never leaves the Android Keystore, the way core's login store seals
 * passwords. Each value gets a fresh IV the provider chooses. [loadKey] is replaced in tests.
 */
internal class KeystoreTokenCipher(
    private val keyAlias: String,
    private val loadKey: () -> SecretKey = { keystoreKey(keyAlias) },
) : TokenCipher {
    @Volatile private var key: SecretKey? = null

    override fun seal(value: String): String? =
        keystore {
            val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
            val sealed = cipher.doFinal(value.encodeToByteArray())
            Base64.encode(cipher.iv) + SEPARATOR + Base64.encode(sealed)
        }

    override fun open(sealed: String): String? {
        val parts = sealed.split(SEPARATOR)
        if (parts.size != 2) return null
        return keystore {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, Base64.decode(parts[0])))
            cipher.doFinal(Base64.decode(parts[1])).decodeToString()
        }
    }

    /** Synchronized so that two first uses cannot both generate, and replace, the key. */
    private fun key(): SecretKey = key ?: synchronized(this) { key ?: loadKey().also { key = it } }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val SEPARATOR = ":"
    }
}

/** The result of [work], or null for each way the Keystore and a damaged value fail. */
private fun <T> keystore(work: () -> T): T? =
    try {
        work()
    } catch (expected: GeneralSecurityException) {
        null
    } catch (expected: ProviderException) {
        // AndroidKeyStore reports some key failures outside GeneralSecurityException.
        null
    } catch (expected: IOException) {
        null
    } catch (expected: IllegalArgumentException) {
        // Text that is not Base64, or an IV of the wrong length.
        null
    }

private const val KEYSTORE = "AndroidKeyStore"
private const val KEY_BITS = 256

private fun keystoreKey(keyAlias: String): SecretKey =
    KeyStore
        .getInstance(KEYSTORE)
        .apply { load(null) }
        .getEntry(keyAlias, null)
        .let { it as? KeyStore.SecretKeyEntry }
        ?.secretKey
        ?: generateKey(keyAlias)

private fun generateKey(keyAlias: String): SecretKey =
    KeyGenerator
        .getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        .apply {
            init(
                KeyGenParameterSpec
                    .Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_BITS)
                    .build(),
            )
        }.generateKey()
