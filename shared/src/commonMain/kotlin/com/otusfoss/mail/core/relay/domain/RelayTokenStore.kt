package com.otusfoss.mail.core.relay.domain

import com.otusfoss.mail.core.settings.domain.ImageRoute

/**
 * The static token of the user's own relay, and the relay it is for: [origin] is that relay's
 * `https://` origin, as `ImageRoute.OwnRelay` keeps it. It is a credential like a password: it
 * lives only in a [RelayTokenStore], never in the saved settings, and its text form hides it so it
 * cannot reach a log.
 */
class RelayToken(
    val value: String,
    val origin: String,
) {
    override fun equals(other: Any?): Boolean = other is RelayToken && other.value == value && other.origin == origin

    override fun hashCode(): Int = 31 * value.hashCode() + origin.hashCode()

    override fun toString(): String = "RelayToken(<hidden>, $origin)"
}

/**
 * Keeps the one [RelayToken] of the user's own relay as safely as the platform keeps login
 * passwords: sealed by the Android Keystore, or as an iOS Keychain item. The store ties the token
 * to its relay, so a token saved for one relay is never read for another. No call throws. The
 * calls reach the platform's key store, so they run off the main thread.
 */
interface RelayTokenStore {
    /** The token saved for the relay at [origin]; null when none is, or it is another relay's or does not open. */
    fun read(origin: String): RelayToken?

    /** Saves [token] in place of any earlier one, of any relay. False when the platform refused. */
    fun write(token: RelayToken): Boolean

    /** Forgets the token. False when the platform refused, and the token may still be there. */
    fun clear(): Boolean
}

/**
 * Forgets a token no route uses: one left behind when [route] is not an own relay, such as after
 * a process that ended between saving the route and clearing the token.
 */
fun RelayTokenStore.forgetUnlessUsedBy(route: ImageRoute): Boolean = route is ImageRoute.OwnRelay || clear()
