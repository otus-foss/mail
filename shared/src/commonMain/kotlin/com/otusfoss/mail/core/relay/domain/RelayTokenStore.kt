package com.otusfoss.mail.core.relay.domain

/**
 * The static token of the user's own relay. It is a credential like a password: it lives only in
 * a [RelayTokenStore], never in the saved settings, and its text form hides it so it cannot reach
 * a log.
 */
class RelayToken(
    val value: String,
) {
    override fun equals(other: Any?): Boolean = other is RelayToken && other.value == value

    override fun hashCode(): Int = value.hashCode()

    override fun toString(): String = "RelayToken(<hidden>)"
}

/**
 * Keeps the one [RelayToken] of the user's own relay as safely as the platform keeps login
 * passwords: sealed by the Android Keystore, or as an iOS Keychain item. No call throws.
 */
interface RelayTokenStore {
    /** The saved token; null when there is none or the platform cannot open it now. */
    fun read(): RelayToken?

    /** Saves [token] in place of any earlier one. False when the platform refused, and nothing changed. */
    fun write(token: RelayToken): Boolean

    /** Forgets the token. */
    fun clear()
}
