package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.remoteimages.domain.MAX_IMAGE_PIXELS

/** The width and height an image's header declares, read without decoding any pixels. */
internal data class ImageSize(
    val width: Long,
    val height: Long,
)

/** The size of [width] by [height], or null when the header was cut short before either. */
internal fun sizeOrNull(
    width: Long?,
    height: Long?,
): ImageSize? = if (width != null && height != null) ImageSize(width, height) else null

/** Each side is checked first, so two 32-bit sides cannot overflow the product into a small number. */
internal fun ImageSize.isAcceptable(): Boolean =
    width in 1..MAX_IMAGE_PIXELS && height in 1..MAX_IMAGE_PIXELS && width * height <= MAX_IMAGE_PIXELS
