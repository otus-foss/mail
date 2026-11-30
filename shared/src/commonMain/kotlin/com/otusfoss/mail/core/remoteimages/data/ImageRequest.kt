package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.request
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLProtocol
import io.ktor.http.contentLength
import io.ktor.utils.io.readBuffer
import kotlinx.io.readByteArray

/** What one request of an image gave: a final [Done] result, or a [Redirect] still to check. */
internal sealed interface Hop {
    class Done(
        val fetch: ImageFetch,
    ) : Hop

    class Redirect(
        val location: String,
    ) : Hop
}

/**
 * One GET of an image address over [client], with the same fixed headers on every hop and both
 * platforms. It never sends a Cookie or a Referer, and never reads `Set-Cookie`. Only `200 OK` has a
 * body worth reading: no Range is ever sent, so another 2xx such as `206` is refused like a 4xx.
 */
internal class ImageRequest(
    private val client: HttpClient,
) {
    /** Requests [address], reading at most [cap] bytes of its body; [spend] counts what was read. */
    suspend fun send(
        address: ImageAddress,
        cap: Long,
        spend: (Long) -> Unit,
    ): Hop =
        client
            .prepareGet(address.text) {
                expectSuccess = false
                FIXED_HEADERS.forEach { (name, value) -> header(name, value) }
            }.execute { response -> response.hop(address, cap, spend) }

    private suspend fun HttpResponse.hop(
        address: ImageAddress,
        cap: Long,
        spend: (Long) -> Unit,
    ): Hop {
        val code = status.value
        return when {
            !reached(address) -> Hop.Done(REFUSED)
            code in REDIRECTS -> headers[HttpHeaders.Location]?.let(Hop::Redirect) ?: Hop.Done(REFUSED)
            code == HttpStatusCode.TooManyRequests.value || code in SERVER_ERRORS -> Hop.Done(TRANSIENT)
            status == HttpStatusCode.OK -> Hop.Done(image(cap, spend))
            else -> Hop.Done(REFUSED)
        }
    }

    /**
     * Whether this answer is from [address] itself. A client that followed a redirect on its own
     * would skip the checks of each hop, so its answer is refused.
     */
    private fun HttpResponse.reached(address: ImageAddress): Boolean {
        val url = request.url
        return url.protocol == URLProtocol.HTTPS && url.host == address.host && url.port == HTTPS_PORT
    }

    /**
     * The body as an image, read while it streams up to [cap] bytes and one more, so a body larger
     * than its `Content-Length` claimed is caught too. A compressed body is refused: it was asked
     * for as `identity`, and nothing here decompresses it.
     */
    private suspend fun HttpResponse.image(
        cap: Long,
        spend: (Long) -> Unit,
    ): ImageFetch {
        if (!mayRead(cap)) return REFUSED
        val bytes = bodyAsChannel().readBuffer(cap + 1).readByteArray()
        spend(bytes.size.toLong())
        val type = bytes.takeIf { it.size <= cap }?.let(::acceptedImageType)
        return type?.let { ImageFetch.Fetched(CachedImage(bytes, it)) } ?: REFUSED
    }

    /** Whether the headers allow reading the body: a length within [cap], and no content coding. */
    private fun HttpResponse.mayRead(cap: Long): Boolean {
        val encoding = headers[HttpHeaders.ContentEncoding]?.trim()
        return (contentLength() ?: 0) <= cap &&
            (encoding.isNullOrEmpty() || encoding.equals(IDENTITY, ignoreCase = true))
    }
}

/**
 * Sent on every request, in this order. The User-Agent is a bare `Mozilla/5.0`: it names no app,
 * version, platform, or device, so a sender cannot tell Otus or its platform from it, and it matches
 * what privacy image proxies send, such as Apple Mail's, so it blends with them; some image hosts
 * refuse a request with no User-Agent at all. `identity` keeps compressed bodies from being expanded.
 */
internal val FIXED_HEADERS: List<Pair<String, String>> =
    listOf(
        HttpHeaders.UserAgent to "Mozilla/5.0",
        HttpHeaders.Accept to "image/avif,image/webp,image/png,image/jpeg,image/gif",
        HttpHeaders.AcceptLanguage to "en",
        HttpHeaders.AcceptEncoding to IDENTITY,
    )

private const val IDENTITY = "identity"
private const val HTTPS_PORT = 443
private const val FIRST_SERVER_ERROR = 500
private const val LAST_SERVER_ERROR = 599
private val SERVER_ERRORS = FIRST_SERVER_ERROR..LAST_SERVER_ERROR

/** The redirects a GET follows; 300, 304, and 305 are refused like any other answer that is no image. */
private val REDIRECTS =
    listOf(
        HttpStatusCode.MovedPermanently,
        HttpStatusCode.Found,
        HttpStatusCode.SeeOther,
        HttpStatusCode.TemporaryRedirect,
        HttpStatusCode.PermanentRedirect,
    ).map { it.value }.toSet()
