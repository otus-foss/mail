package com.otusfoss.mail.core.relay.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** Where [KeystoreTokenCipher] gets its key; replaced in tests, which have no device Keystore. */
internal interface TokenKeys {
    /** The key, made on first use. Throws what the Keystore throws. */
    fun key(): SecretKey

    /** Deletes the key, so the next [key] makes a new one. */
    fun forget()
}

/** A non-exportable AES-256-GCM key under [alias] in the Android Keystore. */
internal class KeystoreTokenKeys(
    private val alias: String,
) : TokenKeys {
    override fun key(): SecretKey =
        (keystore().getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.secretKey ?: generate()

    override fun forget() = keystore().deleteEntry(alias)

    private fun keystore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private fun generate(): SecretKey =
        KeyGenerator
            .getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
            .apply {
                init(
                    KeyGenParameterSpec
                        .Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(KEY_BITS)
                        .build(),
                )
            }.generateKey()

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_BITS = 256
    }
}
