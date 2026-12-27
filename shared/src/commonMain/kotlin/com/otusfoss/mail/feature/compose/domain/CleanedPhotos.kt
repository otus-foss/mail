package com.otusfoss.mail.feature.compose.domain

import com.otusfoss.mail.core.files.PickedFile
import com.otusfoss.mail.core.files.UploadException
import com.otusfoss.mail.core.files.UploadFailure
import kotlin.random.Random

/** Whether this is a JPEG, PNG, WebP, HEIF, or AVIF image, whose metadata [cleaned] can remove. */
val PickedFile.cleanable: Boolean get() = type.lowercase() in CLEANABLE_TYPES

/**
 * This file under the image type its first bytes show, when the picker named no type or only a
 * general one, so such a photo is still [cleanable]. A file that cannot be read stays as it is.
 */
suspend fun PickedFile.typedByContent(): PickedFile {
    val general = type.isBlank() || type == GENERIC_TYPE || type == "*/*" || type.startsWith("image/")
    if (cleanable || !general) return this
    val shown =
        try {
            imageType(read())
        } catch (expected: UploadException) {
            null
        }
    return if (shown == null) this else PickedFile(name, shown, size) { read(it) }
}

/**
 * This photo without its metadata, see [withoutImageMetadata], under a random name that keeps
 * only its extension, so recipients learn neither where, when, nor with what it was taken. A
 * photo whose metadata cannot be told apart fails to read rather than going with it.
 */
fun PickedFile.cleaned(): PickedFile {
    val extension =
        name
            .substringAfterLast('.', missingDelimiterValue = "")
            .lowercase()
            .takeIf { it.length in 1..MAX_EXTENSION && it.all(Char::isLetterOrDigit) }
    val random = (1..NAME_DIGITS).joinToString("") { Random.nextInt(HEX).toString(HEX) }
    return PickedFile("photo-$random" + extension?.let { ".$it" }.orEmpty(), type, size) { maxBytes ->
        withoutImageMetadata(read(maxBytes)) ?: throw UploadException(UploadFailure.Failed)
    }
}

private val CLEANABLE_TYPES =
    setOf("image/jpeg", "image/jpg", "image/png", "image/webp", "image/heic", "image/heif", "image/avif")
private const val GENERIC_TYPE = "application/octet-stream"
private const val NAME_DIGITS = 8
private const val MAX_EXTENSION = 4
private const val HEX = 16
