package com.otusfoss.mail.core.relay.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Why the app stopped using a relay's Privacy Pass keys: the relay may be giving this device keys of
 * its own, which would let it recognise the device's tunnels, or the app cannot check that it does
 * not. Settings say so while it lasts.
 */
@Serializable
enum class RelayKeyProblem {
    /** The directory or the mirror lists more than three keys, or new keys came faster than rotation allows. */
    @SerialName("too_many_keys")
    TooManyKeys,

    /** The directory lists a key the relay's independent key mirror does not. */
    @SerialName("key_not_in_mirror")
    KeyNotInMirror,

    /** The directory does not list the mirror's issuing key with the mirror's not-before time. */
    @SerialName("issuing_key_mismatch")
    IssuingKeyMismatch,

    /**
     * The key mirror could not be read for a day, or not yet at all, so no key is confirmed. This
     * one lifts by itself once a fetch succeeds.
     */
    @SerialName("mirror_unreachable")
    MirrorUnreachable,
}

/**
 * Where the Otus relay's operator publishes its current token keys, apart from the relay, in the
 * issuer directory format. The owner of the relay sets this to the list's raw `https://` address
 * once the list is published.
 *
 * While it is empty, the app skips the mirror check for the Otus relay, as it does for a relay
 * without a mirror, so key consistency for the default relay then rests only on refusing a
 * directory with more than three keys and keys that change faster than rotation allows. Those rules
 * cannot catch a relay that gives this device a key of its own from the start.
 */
const val OTUS_RELAY_KEY_MIRROR_URL: String = ""
