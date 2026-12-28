package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.JmapException
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.messages.domain.MessageContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.supervisorScope
import kotlin.io.encoding.Base64

/**
 * Resolves a bounded set of CID images without allowing repeated references to expand the
 * document beyond its memory budget. Missing or oversized images keep their original addresses.
 */
internal suspend fun MessageContent.withInlineImages(
    parts: List<EmailBodyPart>,
    loader: PictureLoader,
): MessageContent {
    val html = html?.takeIf { it.html.length <= MAX_HTML_CHARS } ?: return this
    val images = supervisorScope { InlineImages(html.html, parts, loader, this).resolve() }
    return if (images.isEmpty()) {
        this
    } else {
        val inlined = CID_URI.replace(html.html) { match -> images[match.groupValues[1].lowercase()] ?: match.value }
        copy(html = html.copy(html = inlined))
    }
}

/**
 * The images of one document. They are charged to the budget one by one in the order of [parts], at
 * their real size, so which ones show does not depend on which arrives first. Loads run on [scope],
 * whose failures must not stop each other.
 */
private class InlineImages(
    html: String,
    parts: List<EmailBodyPart>,
    private val loader: PictureLoader,
    private val scope: CoroutineScope,
) {
    private val references = CID_URI.findAll(html).groupingBy { it.groupValues[1].lowercase() }.eachCount()
    private val images =
        parts
            .asSequence()
            .distinctBy { it.cid?.lowercase() }
            .take(MAX_INLINE_PARTS)
            .mapNotNull { part ->
                val cid = part.cid?.lowercase() ?: return@mapNotNull null
                references[cid]?.let { count -> InlineImage(part, cid, count) }
            }.toList()
    private val loads = mutableMapOf<InlineImage, Deferred<ByteArray?>>()
    private var remainingBytes = MAX_TOTAL_INLINE_BYTES
    private var remainingChars = MAX_HTML_CHARS.toLong() - html.length

    suspend fun resolve(): Map<String, String> =
        buildMap {
            images.forEachIndexed { index, image ->
                val limit = minOf(MAX_INLINE_BYTES, remainingBytes)
                if (limit <= 0 || image.size !in 0..limit) return@forEachIndexed
                if (image.charsFor(image.size) > remainingChars) return@forEachIndexed

                loadAhead(index)
                val bytes = loaded(image, limit) ?: return@forEachIndexed
                remainingBytes -= bytes.size
                val added = image.charsFor(bytes.size.toLong())
                if (added > remainingChars) return@forEachIndexed
                remainingChars -= added
                put(image.cid, image.prefix + Base64.encode(bytes))
            }
            // Only images whose real sizes left no room for them are still on their way.
            scope.coroutineContext.cancelChildren()
        }

    /**
     * Starts the image at [index] and the ones after it, up to [PICTURES_AT_ONCE] together. An image
     * starts early only while the ones before it have known sizes and leave it the full limit, so
     * near the end of the budget they come one at a time and what is in memory at once stays bounded.
     */
    private fun loadAhead(index: Int) {
        var bytesLeft = remainingBytes
        var charsLeft = remainingChars
        for ((ahead, image) in images.drop(index).take(PICTURES_AT_ONCE).withIndex()) {
            val chars = image.charsFor(image.size)
            val hasRoom = image.size in 1..MAX_INLINE_BYTES && bytesLeft >= MAX_INLINE_BYTES && chars <= charsLeft
            if (ahead > 0 && !hasRoom) return
            val limit = minOf(MAX_INLINE_BYTES, bytesLeft)
            loads.getOrPut(image) { scope.async { loader.load(image.part, image.type, limit) } }
            if (image.size == 0L) return
            bytesLeft -= image.size
            charsLeft -= chars
        }
    }

    /**
     * The bytes of [image] once they are here; null when it cannot show. One that is larger than
     * [limit] was read up to it, so it costs that much of the budget.
     */
    private suspend fun loaded(
        image: InlineImage,
        limit: Long,
    ): ByteArray? {
        val bytes =
            try {
                loads.remove(image)?.await()
            } catch (expected: JmapException.ResponseTooLarge) {
                remainingBytes -= limit
                null
            } catch (expected: JmapException) {
                null
            }
        if (bytes == null || bytes.size <= limit) return bytes
        remainingBytes -= limit
        return null
    }
}

/** An image [part] that the document shows [count] times under [cid]. */
private class InlineImage(
    val part: EmailBodyPart,
    val cid: String,
    private val count: Int,
) {
    val size: Long = part.size
    val type: String = part.type?.lowercase()?.takeIf(IMAGE_MEDIA_TYPE::matches) ?: IMAGE_TYPE
    val prefix = "data:$type;base64,"

    /** What the image adds to the document when it takes [bytes]. */
    fun charsFor(bytes: Long): Long = (prefix.length + base64Length(bytes)) * count
}

/** How many embedded pictures load at once, which leaves OkHttp's fifth connection to a server free. */
internal const val PICTURES_AT_ONCE = 4

/** The largest embedded picture a mail shows. */
internal const val MAX_INLINE_BYTES = 5L * 1024 * 1024
private const val MAX_TOTAL_INLINE_BYTES = 8L * 1024 * 1024
private const val MAX_HTML_CHARS = 12 * 1024 * 1024
private const val MAX_INLINE_PARTS = 32

/** The type is inserted into an HTML attribute, so keep only a plain image media type. */
private val IMAGE_MEDIA_TYPE = Regex("""image/[a-z0-9.+-]+""")
private const val IMAGE_TYPE = "image/png"

private fun base64Length(bytes: Long): Long = ((bytes + BASE64_BYTES - 1) / BASE64_BYTES) * BASE64_CHARS

private const val BASE64_BYTES = 3
private const val BASE64_CHARS = 4
