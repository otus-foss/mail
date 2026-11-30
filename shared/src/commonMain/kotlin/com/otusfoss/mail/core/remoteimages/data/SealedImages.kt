package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.storage.TextCipher
import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.ImageType
import kotlin.io.encoding.Base64

/** [image] as sealed text: its type's name, a line break, and its bytes in Base64, sealed under [context]. */
internal fun sealImage(
    cipher: TextCipher,
    image: CachedImage,
    context: String,
): String = cipher.seal("${image.type.name}\n${Base64.encode(image.bytes)}", context)

/** The image sealed into [sealed] under [context]; null when it does not open or is not an image the cache wrote. */
internal fun openImage(
    cipher: TextCipher,
    sealed: String,
    context: String,
): CachedImage? {
    val text = cipher.open(sealed, context) ?: return null
    val type = ImageType.entries.firstOrNull { it.name == text.substringBefore('\n') }
    val bytes =
        try {
            Base64.decode(text.substringAfter('\n'))
        } catch (_: IllegalArgumentException) {
            null
        }
    return if (type != null && bytes != null) CachedImage(bytes, type) else null
}
