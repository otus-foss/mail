package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.request
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLProtocol
import io.ktor.http.contentLength
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlinx.io.Buffer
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
                // Set, not appended, so an engine default such as OkHttp's gzip can never join them.
                FIXED_HEADERS.forEach { (name, value) -> headers[name] = value }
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
     * Whether this answer is from [address] itself, its path and query included. A client that
     * followed a redirect on its own would skip the checks of each hop, so its answer is refused.
     */
    private fun HttpResponse.reached(address: ImageAddress): Boolean {
        val url = request.url
        return url.protocol == URLProtocol.HTTPS &&
            url.host == address.host &&
            url.port == HTTPS_PORT &&
            url.encodedPathAndQuery == address.target
    }

    /**
     * The body as an image, read in pieces while it streams, up to [cap] bytes and one more, so a
     * body larger than its `Content-Length` claimed is caught too. Each piece is charged to [spend]
     * as it arrives, so a body cut off midway still counts. A body that ended early, by its
     * channel's failure or short of its `Content-Length`, is transient and never kept as an image.
     */
    private suspend fun HttpResponse.image(
        cap: Long,
        spend: (Long) -> Unit,
    ): ImageFetch {
        if (!mayRead(cap)) return REFUSED
        val channel = bodyAsChannel()
        val body = channel.readCapped(cap, spend)
        channel.closedCause?.let { throw it }
        val declared = contentLength()
        return when {
            body.size > cap -> REFUSED
            declared != null && declared != body.size.toLong() -> TRANSIENT
            else -> acceptedImageType(body)?.let { ImageFetch.Fetched(CachedImage(body, it)) } ?: REFUSED
        }
    }

    /**
     * Whether the headers allow reading the body: a length within [cap], and no content coding in
     * any `Content-Encoding` field. A compressed body was not asked for, and nothing here expands it.
     */
    private fun HttpResponse.mayRead(cap: Long): Boolean {
        val codings =
            headers
                .getAll(HttpHeaders.ContentEncoding)
                .orEmpty()
                .flatMap { it.split(',') }
                .map(String::trim)
                .filter(String::isNotEmpty)
        return (contentLength() ?: 0) <= cap && codings.all { it.equals(IDENTITY, ignoreCase = true) }
    }
}

/** Reads up to [cap] bytes and one more, charging each piece to [spend] as it arrives. */
private suspend fun ByteReadChannel.readCapped(
    cap: Long,
    spend: (Long) -> Unit,
): ByteArray {
    val body = Buffer()
    val piece = ByteArray(PIECE_BYTES)
    var read = 0
    while (read >= 0 && body.size <= cap) {
        read = readAvailable(piece, 0, minOf(PIECE_BYTES.toLong(), cap + 1 - body.size).toInt())
        if (read > 0) {
            body.write(piece, 0, read)
            spend(read.toLong())
        }
    }
    return body.readByteArray()
}

/**
 * The User-Agent for requests that would otherwise send the platform's own: it names no app,
 * version, platform, or device.
 */
const val GENERIC_USER_AGENT = "Mozilla/5.0"

/**
 * Sent on every request, in this order. With [GENERIC_USER_AGENT] a sender cannot tell Otus or its
 * platform from it, and it matches what privacy image proxies send, such as Apple Mail's, so it
 * blends with them; some image hosts refuse a request with no User-Agent at all. `identity` keeps
 * compressed bodies from being expanded.
 */
internal val FIXED_HEADERS: List<Pair<String, String>> =
    listOf(
        HttpHeaders.UserAgent to GENERIC_USER_AGENT,
        HttpHeaders.Accept to "image/avif,image/webp,image/png,image/jpeg,image/gif",
        HttpHeaders.AcceptLanguage to "en",
        HttpHeaders.AcceptEncoding to IDENTITY,
    )

private const val IDENTITY = "identity"
private const val HTTPS_PORT = 443
private const val PIECE_BYTES = 64 * 1024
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
