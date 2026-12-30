package com.otusfoss.mail.app

import com.otusfoss.mail.core.relay.data.RelayCredentialsByAuth
import com.otusfoss.mail.core.relay.data.RelayHttp
import com.otusfoss.mail.core.relay.data.RelayTransport
import com.otusfoss.mail.core.relay.data.platformRelayHttp
import com.otusfoss.mail.core.relay.data.platformRelayTransport
import com.otusfoss.mail.core.relay.data.privacypass.PrivacyPassTokens
import com.otusfoss.mail.core.relay.data.privacypass.RelayTokenRecord
import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayCredentials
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/**
 * The relay the image route in [settings] names, and the clients that reach it: the Otus relay with
 * Privacy Pass tokens kept in [tokenRecords], or the user's own relay with the static token in
 * [ownRelayToken], read on [io] and only for that route. The transport from [transport] is built on
 * the first fetch with a relay route, and the Privacy Pass pool, with its client from [http], on
 * the first use of the Otus relay, so a start, the direct route, and an own relay build no more
 * than they need, and the direct route never reaches the network here. Token refills run in
 * [scope].
 */
internal class ImageRelay(
    private val settings: () -> ReadBehavior,
    private val ownRelayToken: RelayTokenStore,
    private val tokenRecords: DeviceStore<String, RelayTokenRecord>?,
    private val scope: CoroutineScope,
    private val io: CoroutineContext = Dispatchers.IO,
    private val http: () -> RelayHttp = ::platformRelayHttp,
    private val transport: (RelayCredentials) -> RelayTransport = ::platformRelayTransport,
) : MessageImageFetcher {
    private val privacyPass by lazy { PrivacyPassTokens(http(), tokenRecords, scope) }
    private val tunnels by lazy { transport(RelayCredentialsByAuth(LazyPrivacyPass())) }

    /** Fetches through the relay the route names when the fetch starts; the direct route fails every image untried. */
    override suspend fun fetchAll(
        loginId: String,
        urls: List<String>,
        messageBytes: Long,
        progress: FetchProgress,
    ): Map<String, ImageFetch> {
        val relay = endpoint() ?: return urls.associateWith { ImageFetch.Failed(FetchFailure.RelayUnavailable) }
        return RelayImageFetcher(tunnels, endpoint = { relay }).fetchAll(loginId, urls, messageBytes, progress)
    }

    /** Tops up the Otus relay's Privacy Pass tokens when few are left; nothing for any other route. */
    suspend fun refillTokens() {
        if (settings().imageRoute != ImageRoute.OtusRelay) return
        val relay = endpoint() ?: return
        if (relay.auth == RelayAuth.PrivacyPass) privacyPass.refillIfLow(relay)
    }

    /**
     * The current route's relay, or null for the direct route and an own relay without a usable
     * address. The own relay's token is read only for that route, on [io], and only the one saved
     * for its origin is sent.
     */
    private suspend fun endpoint(): RelayEndpoint? {
        val route = settings().imageRoute
        if (route !is ImageRoute.OwnRelay) return route.relayEndpoint(token = null)
        return withContext(io) { route.relayEndpoint(ownRelayToken) }
    }

    /** The Privacy Pass pool, built only when a tunnel to the Otus relay asks for a token. */
    private inner class LazyPrivacyPass : RelayCredentials {
        override suspend fun prepare(endpoint: RelayEndpoint) = privacyPass.prepare(endpoint)

        override suspend fun next(endpoint: RelayEndpoint): String? = privacyPass.next(endpoint)

        override suspend fun rejected(
            endpoint: RelayEndpoint,
            value: String,
        ) = privacyPass.rejected(endpoint, value)
    }
}
