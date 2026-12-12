package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.storage.TextCipher
import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.ImageType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/**
 * [image] sealed under [context] with the cipher's byte sealing: one byte naming its type, then its
 * bytes as they are, with no text or Base64 in between.
 */
internal fun sealImage(
    cipher: TextCipher,
    image: CachedImage,
    context: String,
): ByteArray =
    cipher.sealBytes(
        ByteArray(image.bytes.size + 1).also { content ->
            content[0] = image.type.code
            image.bytes.copyInto(content, destinationOffset = 1)
        },
        context,
    )

/**
 * The image sealed into [sealed] under [context]; null when it does not open or is not an image the
 * cache wrote, such as a file a build before byte sealing wrote as text.
 */
internal fun openImage(
    cipher: TextCipher,
    sealed: ByteArray,
    context: String,
): CachedImage? {
    val content = cipher.openBytes(sealed, context) ?: return null
    val type = content.firstOrNull()?.let { code -> ImageType.entries.firstOrNull { it.code == code } }
    return type?.let { CachedImage(content.copyOfRange(1, content.size), it) }
}

/** The byte a sealed image starts with, fixed per type so reordering [ImageType] changes nothing on disk. */
private val ImageType.code: Byte
    get() =
        when (this) {
            ImageType.Jpeg -> JPEG_CODE
            ImageType.Png -> PNG_CODE
            ImageType.Gif -> GIF_CODE
            ImageType.WebP -> WEBP_CODE
            ImageType.Avif -> AVIF_CODE
        }

/** [image] sealed on the IO dispatcher, or null when the cipher fails. */
internal suspend fun sealedImage(
    cipher: TextCipher,
    image: CachedImage,
    context: String,
): ByteArray? = withContext(Dispatchers.IO) { guarded { sealImage(cipher, image, context) } }.getOrNull()

/**
 * [sealed] opened on the IO dispatcher: the image, or null when it does not open, or a failure when
 * the cipher throws, which says nothing about the file.
 */
internal suspend fun openedImage(
    cipher: TextCipher,
    sealed: ByteArray,
    context: String,
): Result<CachedImage?> = withContext(Dispatchers.IO) { guarded { openImage(cipher, sealed, context) } }

/** [block]'s result, or its failure for anything it throws but cancellation. */
internal inline fun <T> guarded(block: () -> T): Result<T> =
    runCatching(block).onFailure { if (it is CancellationException) throw it }

private const val JPEG_CODE: Byte = 1
private const val PNG_CODE: Byte = 2
private const val GIF_CODE: Byte = 3
private const val WEBP_CODE: Byte = 4
private const val AVIF_CODE: Byte = 5
