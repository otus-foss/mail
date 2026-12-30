package com.otusfoss.mail.feature.read.presentation

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryGetValue
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFNumberCreate
import platform.CoreFoundation.CFNumberGetValue
import platform.CoreFoundation.CFNumberRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFNumberIntType
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.ImageIO.CGImageSourceCopyPropertiesAtIndex
import platform.ImageIO.CGImageSourceCreateThumbnailAtIndex
import platform.ImageIO.CGImageSourceCreateWithURL
import platform.ImageIO.CGImageSourceRef
import platform.ImageIO.kCGImagePropertyPixelHeight
import platform.ImageIO.kCGImagePropertyPixelWidth
import platform.ImageIO.kCGImageSourceCreateThumbnailFromImageAlways
import platform.ImageIO.kCGImageSourceCreateThumbnailWithTransform
import platform.ImageIO.kCGImageSourceShouldCacheImmediately
import platform.ImageIO.kCGImageSourceThumbnailMaxPixelSize

/**
 * The image in the file at [path], upright, on white, and at most [MAX_SIDE] pixels a side. Null for
 * a damaged file, and for one that claims more pixels than any camera takes.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun decodeImagePage(path: String): ImageBitmap? {
    val source = withFileUrl(path) { CGImageSourceCreateWithURL(it, null) } ?: return null
    try {
        val image = if (hasDecodableSize(source)) decode(source) else null
        return image?.let(::drawAndRelease)
    } finally {
        CFRelease(source)
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun drawAndRelease(image: CGImageRef): ImageBitmap? =
    try {
        val size = IntSize(CGImageGetWidth(image).toInt(), CGImageGetHeight(image).toInt())
        whiteBitmap(size) { context ->
            CGContextDrawImage(context, CGRectMake(0.0, 0.0, size.width.toDouble(), size.height.toDouble()), image)
        }
    } finally {
        CGImageRelease(image)
    }

/** Core's limit for decoding an image, about 268 million pixels, read before anything is decoded. */
@OptIn(ExperimentalForeignApi::class)
private fun hasDecodableSize(source: CGImageSourceRef): Boolean {
    val properties = CGImageSourceCopyPropertiesAtIndex(source, 0u, null) ?: return false
    try {
        val width = properties.intValue(kCGImagePropertyPixelWidth) ?: 0
        val height = properties.intValue(kCGImagePropertyPixelHeight) ?: 0
        return width > 0 && height > 0 && width.toLong() * height <= MAX_IMAGE_PIXELS
    } finally {
        CFRelease(properties)
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun CFDictionaryRef.intValue(key: CFStringRef?): Int? =
    memScoped {
        val number: CFNumberRef = CFDictionaryGetValue(this@intValue, key)?.reinterpret() ?: return null
        val result = alloc<IntVar>()
        if (CFNumberGetValue(number, kCFNumberIntType, result.ptr)) result.value else null
    }

/** ImageIO's thumbnail samples down while it decodes, so a huge photo takes no full-size bitmap. */
@OptIn(ExperimentalForeignApi::class)
private fun decode(source: CGImageSourceRef): CGImageRef? =
    memScoped {
        val side = alloc<IntVar>().apply { value = MAX_SIDE }
        val maxSide = CFNumberCreate(null, kCFNumberIntType, side.ptr)
        val options =
            CFDictionaryCreateMutable(
                null,
                DECODE_OPTION_COUNT,
                kCFTypeDictionaryKeyCallBacks.ptr,
                kCFTypeDictionaryValueCallBacks.ptr,
            )
        try {
            CFDictionarySetValue(options, kCGImageSourceCreateThumbnailFromImageAlways, kCFBooleanTrue)
            // Turns the image as its orientation says.
            CFDictionarySetValue(options, kCGImageSourceCreateThumbnailWithTransform, kCFBooleanTrue)
            CFDictionarySetValue(options, kCGImageSourceShouldCacheImmediately, kCFBooleanTrue)
            CFDictionarySetValue(options, kCGImageSourceThumbnailMaxPixelSize, maxSide)
            CGImageSourceCreateThumbnailAtIndex(source, 0u, options)
        } finally {
            CFRelease(options)
            CFRelease(maxSide)
        }
    }

private const val MAX_IMAGE_PIXELS = 1L shl 28
private const val DECODE_OPTION_COUNT = 4L
