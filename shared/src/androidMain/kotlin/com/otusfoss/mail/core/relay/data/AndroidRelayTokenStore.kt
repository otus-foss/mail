package com.otusfoss.mail.core.relay.data

import android.content.Context
import android.content.SharedPreferences
import com.otusfoss.mail.core.relay.domain.RelayToken
import com.otusfoss.mail.core.relay.domain.RelayTokenStore

/**
 * The relay token in app-private preferences of its own, sealed by [KeystoreTokenCipher], as core's
 * `AndroidLoginStore` keeps login passwords. Only the sealed text is ever written; app backup is
 * off, so it does not leave the device either. The relay's origin is sealed in with the token, so
 * it opens only for the relay it was saved for. Each change is one synchronous commit.
 */
class AndroidRelayTokenStore internal constructor(
    private val preferences: SharedPreferences,
    private val cipher: TokenCipher,
) : RelayTokenStore {
    constructor(
        context: Context,
        preferencesName: String = "otus_relay_token",
        keyAlias: String = "otus.relay.token",
    ) : this(
        context.applicationContext.getSharedPreferences(preferencesName, Context.MODE_PRIVATE),
        KeystoreTokenCipher(KeystoreTokenKeys(keyAlias)),
    )

    override fun read(origin: String): RelayToken? =
        preferences.getString(TOKEN, null)?.let { cipher.open(it, origin) }?.let { RelayToken(it, origin) }

    override fun write(token: RelayToken): Boolean {
        val sealed = cipher.seal(token.value, token.origin) ?: return false
        return preferences.edit().putString(TOKEN, sealed).commit()
    }

    override fun clear(): Boolean = preferences.edit().remove(TOKEN).commit()

    private companion object {
        const val TOKEN = "token"
    }
}
