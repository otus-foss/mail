package com.otusfoss.mail.app

import com.otusfoss.mail.core.relay.data.RelayCredentialsByAuth
import com.otusfoss.mail.core.relay.data.platformRelayHttp
import com.otusfoss.mail.core.relay.data.platformRelayTransport
import com.otusfoss.mail.core.relay.data.privacypass.PrivacyPassTokens
import com.otusfoss.mail.core.relay.data.privacypass.RelayTokenRecord
import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.RelayTokenStore
import com.otusfoss.mail.core.relay.domain.relayEndpoint
import com.otusfoss.mail.core.remoteimages.data.RelayImageFetcher
import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.FetchProgress
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import com.otusfoss.mail.core.remoteimages.domain.MessageImageFetcher
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.CoroutineScope

/**
 * The relay the image route in [settings] names, and the clients that reach it: the Otus relay with
 * Privacy Pass tokens kept in [tokenRecords], or the user's own relay with the static token in
 * [ownRelayToken]. Nothing is built before the first fetch or refill with a relay route, so a start
 * and the direct route open no relay client, and the direct route never reaches the network here.
 * Token refills run in [scope].
 */
internal class ImageRelay(
    private val settings: () -> ReadBehavior,
    private val ownRelayToken: RelayTokenStore,
    private val tokenRecords: DeviceStore<String, RelayTokenRecord>?,
    private val scope: CoroutineScope,
) : MessageImageFetcher {
    private val privacyPass by lazy { PrivacyPassTokens(platformRelayHttp(), tokenRecords, scope) }
    private val fetcher by lazy {
        RelayImageFetcher(platformRelayTransport(RelayCredentialsByAuth(privacyPass)), endpoint = { endpoint() })
    }

    override suspend fun fetchAll(
        loginId: String,
        urls: List<String>,
        messageBytes: Long,
        progress: FetchProgress,
    ): Map<String, ImageFetch> =
        if (endpoint() == null) {
            urls.associateWith { ImageFetch.Failed(FetchFailure.RelayUnavailable) }
        } else {
            fetcher.fetchAll(loginId, urls, messageBytes, progress)
        }

    /** Tops up the Otus relay's Privacy Pass tokens when few are left; nothing for any other route. */
    suspend fun refillTokens() {
        val relay = endpoint() ?: return
        if (relay.auth == RelayAuth.PrivacyPass) privacyPass.refillIfLow(relay)
    }

    /** The current route's relay, or null for the direct route; the own relay's token is read only for it. */
    private fun endpoint(): RelayEndpoint? {
        val route = settings().imageRoute
        return route.relayEndpoint(if (route is ImageRoute.OwnRelay) ownRelayToken.read() else null)
    }
}
