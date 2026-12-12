package com.otusfoss.mail.core.settings.domain

/**
 * How remote images travel once the remote images rule allows them. [Direct] lets the message view
 * load them from the sender's servers when the message opens. [OtusRelay] and [OwnRelay] download
 * them in the background, when new mail syncs, through a blind CONNECT relay, and the message view
 * shows them from the device without any network access. One route serves every account.
 */
sealed interface ImageRoute {
    data object Direct : ImageRoute

    /** The relay Otus runs, at [OTUS_RELAY_URL], with anonymous Privacy Pass tokens. */
    data object OtusRelay : ImageRoute

    /**
     * A relay the user runs, at [url], an `https://` origin. Its optional static token is a
     * credential, so it is kept in the platform's protected secret store, never in this setting.
     */
    data class OwnRelay(
        val url: String,
    ) : ImageRoute
}

/** Whether images for this route come from the background cache rather than the message view. */
val ImageRoute.usesRelay: Boolean get() = this != ImageRoute.Direct

/** The relay Otus runs. */
const val OTUS_RELAY_URL: String = "https://relay.otusfoss.com"
