package com.otusfoss.mail.core.relay.domain

/**
 * Why the app stopped using a relay's Privacy Pass keys: the relay may be giving this device keys of
 * its own, which would let it recognise the device's tunnels. Settings say so while it lasts.
 */
enum class RelayKeyProblem {
    /** The directory lists more than three keys, or new keys came faster than rotation allows. */
    TooManyKeys,

    /** The directory lists a key the relay's independent key mirror does not. */
    KeyNotInMirror,
}

/**
 * Where the Otus relay's operator publishes its current token keys, apart from the relay, in the
 * issuer directory format. Empty until the operator publishes the list: the app then skips the
 * mirror check for the Otus relay, as it does for a relay without a mirror. The owner of the relay
 * sets this to the list's raw `https://` address before release.
 */
const val OTUS_RELAY_KEY_MIRROR_URL: String = ""
