package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.relay.data.RelaySession
import com.otusfoss.mail.core.relay.data.RelayTransport
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.TunnelFailure
import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.ImageBudget
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import com.otusfoss.mail.core.remoteimages.domain.MAX_IMAGE_BYTES
import com.otusfoss.mail.core.remoteimages.domain.MAX_MESSAGE_IMAGES
import com.otusfoss.mail.core.remoteimages.domain.MAX_MESSAGE_IMAGE_BYTES
import com.otusfoss.mail.core.remoteimages.domain.RemoteImageFetcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Downloads remote images through the relay the current route names, never directly: each fetch
 * runs in a [RelayTransport] session for its login, and nothing falls back to a direct connection
 * when the relay is missing or fails. [endpoint] gives the relay of the current route, or null when
 * the route is direct, which fails every fetch as [FetchFailure.RelayUnavailable].
 *
 * Every hop is checked by [ImageAddress] before it is requested, at most [MAX_REDIRECTS] redirects
 * are followed, and each sends only the fixed [ImageRequest] headers. A body is read up to its byte
 * cap while it streams, and kept only when its first bytes make an accepted image whose header
 * declares an acceptable size; see [acceptedImageType]. [timeout] bounds each image, redirects
 * included.
 */
class RelayImageFetcher(
    private val transport: RelayTransport,
    private val endpoint: suspend () -> RelayEndpoint?,
    private val timeout: Duration = IMAGE_TIMEOUT,
) : RemoteImageFetcher {
    override suspend fun fetch(
        loginId: String,
        url: String,
        budget: ImageBudget,
    ): ImageFetch = fetchEach(loginId, listOf(url), MessageBytes(budget.maxBytes, budget.maxBytes)).getValue(url)

    /**
     * Fetches the images [urls] of one message for [loginId] in one relay session, one after another
     * in the given order; the caller shuffles them. Only the first [MAX_MESSAGE_IMAGES] distinct
     * addresses are fetched, and together they may read at most [messageBytes], each at most
     * [MAX_IMAGE_BYTES]; the rest fail as [FetchFailure.Refused]. Bytes read for a refused image
     * count too, since they were downloaded. Once the relay fails, the rest fail with it untried.
     * Returns a result for every distinct address, in the order given.
     */
    suspend fun fetchAll(
        loginId: String,
        urls: List<String>,
        messageBytes: Long = MAX_MESSAGE_IMAGE_BYTES,
    ): Map<String, ImageFetch> {
        val distinct = urls.distinct()
        val counted = distinct.take(MAX_MESSAGE_IMAGES)
        val fetched = fetchEach(loginId, counted, MessageBytes(messageBytes, MAX_IMAGE_BYTES))
        return distinct.associateWith { fetched[it] ?: REFUSED }
    }

    private suspend fun fetchEach(
        loginId: String,
        urls: List<String>,
        bytes: MessageBytes,
    ): Map<String, ImageFetch> {
        val addresses = urls.associateWith(ImageAddress::parse)
        val results = addresses.filterValues { it == null }.mapValuesTo(mutableMapOf<String, ImageFetch>()) { REFUSED }
        val wanted = addresses.mapNotNull { (url, address) -> address?.let { url to it } }
        val relay = if (wanted.isEmpty()) null else endpoint()
        if (relay != null) {
            try {
                transport.session(relay, loginId) { session ->
                    wanted.forEach { (url, address) ->
                        results[url] = session.fetchNext(address, bytes, results.values)
                    }
                }
            } catch (_: CancellationException) {
                currentCoroutineContext().ensureActive()
            } catch (_: Exception) {
                // The session itself failed, such as the bridge not starting; what it did not finish fails below.
            }
        }
        return urls.associateWith { results[it] ?: UNAVAILABLE }
    }

    private suspend fun RelaySession.fetchNext(
        address: ImageAddress,
        bytes: MessageBytes,
        earlier: Collection<ImageFetch>,
    ): ImageFetch {
        val cap = bytes.nextCap()
        return when {
            UNAVAILABLE in earlier -> UNAVAILABLE
            cap <= 0 -> REFUSED
            else -> withTimeoutOrNull(timeout) { follow(address, cap, bytes) } ?: TRANSIENT
        }
    }

    /** Requests [address] after allowing its host, following up to [redirectsLeft] more checked redirects. */
    private suspend fun RelaySession.follow(
        address: ImageAddress,
        cap: Long,
        bytes: MessageBytes,
        redirectsLeft: Int = MAX_REDIRECTS,
    ): ImageFetch {
        allow(address.host)
        return when (val hop = request(address, cap, bytes)) {
            is Hop.Done -> hop.fetch
            is Hop.Redirect -> followRedirect(address.redirect(hop.location), cap, bytes, redirectsLeft)
        }
    }

    /** Follows a redirect to [next], the checked target or null, while redirects are left; else refuses the image. */
    private suspend fun RelaySession.followRedirect(
        next: ImageAddress?,
        cap: Long,
        bytes: MessageBytes,
        redirectsLeft: Int,
    ): ImageFetch = next?.takeIf { redirectsLeft > 0 }?.let { follow(it, cap, bytes, redirectsLeft - 1) } ?: REFUSED

    private suspend fun RelaySession.request(
        address: ImageAddress,
        cap: Long,
        bytes: MessageBytes,
    ): Hop =
        try {
            ImageRequest(client).send(address, cap, bytes::spend)
        } catch (_: CancellationException) {
            // Timeouts and cancellation end the fetch; an engine's own cancellation is a failed request.
            currentCoroutineContext().ensureActive()
            Hop.Done(failureAfter(lastFailure))
        } catch (_: Exception) {
            Hop.Done(failureAfter(lastFailure))
        }
}

/** How a message's bytes are shared out: each image may read [perImage], all together [total]. */
private class MessageBytes(
    private val total: Long,
    private val perImage: Long,
) {
    private var spent = 0L

    fun nextCap(): Long = minOf(perImage, total - spent)

    fun spend(count: Long) {
        spent += count
    }
}

/**
 * What a request that threw means, from why the session's latest tunnel failed: a relay that cannot
 * be reached, refuses the credential, or sheds load is unavailable; one that could not reach the
 * image host is a transient failure, and a destination it forbids is refused. Without a tunnel
 * failure the request failed inside the tunnel, such as a reset or timeout, which is transient.
 */
internal fun failureAfter(tunnel: TunnelFailure?): ImageFetch.Failed =
    when (tunnel) {
        TunnelFailure.Unreachable, TunnelFailure.Unauthorized, TunnelFailure.Busy -> UNAVAILABLE
        TunnelFailure.Forbidden -> REFUSED
        TunnelFailure.Upstream, null -> TRANSIENT
    }

/** The most redirects one image may take; each hop is checked like the first address. */
const val MAX_REDIRECTS: Int = 3

/** How long one image may take, redirects included. */
val IMAGE_TIMEOUT: Duration = 30.seconds

internal val REFUSED = ImageFetch.Failed(FetchFailure.Refused)
internal val TRANSIENT = ImageFetch.Failed(FetchFailure.Transient)
internal val UNAVAILABLE = ImageFetch.Failed(FetchFailure.RelayUnavailable)
