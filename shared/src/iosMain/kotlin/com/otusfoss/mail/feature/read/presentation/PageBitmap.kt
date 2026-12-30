package com.otusfoss.mail.feature.read.presentation

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFURLRef
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextFillRect
import platform.CoreGraphics.CGContextRef
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGContextSetInterpolationQuality
import platform.CoreGraphics.CGContextSetRGBFillColor
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.kCGInterpolationHigh
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSURL

/** Calls [read] with the file URL of [path], which is released afterwards. */
@OptIn(ExperimentalForeignApi::class)
internal fun <T> withFileUrl(
    path: String,
    read: (CFURLRef) -> T,
): T? {
    val url: CFURLRef = CFBridgingRetain(NSURL.fileURLWithPath(path))?.reinterpret() ?: return null
    try {
        return read(url)
    } finally {
        CFRelease(url)
    }
}

/** An opaque bitmap of [size]: what [draw] draws, on white. Null when iOS gives no context. */
@OptIn(ExperimentalForeignApi::class)
internal fun whiteBitmap(
    size: IntSize,
    draw: (CGContextRef) -> Unit,
): ImageBitmap? {
    val rowBytes = size.width * BYTES_PER_PIXEL
    val pixels = ByteArray(rowBytes * size.height)
    val colors = CGColorSpaceCreateDeviceRGB()
    try {
        pixels.usePinned { pinned ->
            val context =
                CGBitmapContextCreate(
                    pinned.addressOf(0),
                    size.width.convert(),
                    size.height.convert(),
                    BITS_PER_COMPONENT.convert(),
                    rowBytes.convert(),
                    colors,
                    CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value,
                ) ?: return null
            try {
                CGContextSetRGBFillColor(context, 1.0, 1.0, 1.0, 1.0)
                CGContextFillRect(context, CGRectMake(0.0, 0.0, size.width.toDouble(), size.height.toDouble()))
                CGContextSetInterpolationQuality(context, kCGInterpolationHigh)
                draw(context)
            } finally {
                CGContextRelease(context)
            }
        }
    } finally {
        CGColorSpaceRelease(colors)
    }
    val info = ImageInfo(size.width, size.height, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
    val image = Image.makeRaster(info, pixels, rowBytes)
    val bitmap = image.toComposeImageBitmap()
    image.close()
    return bitmap
}

private const val BYTES_PER_PIXEL = 4
private const val BITS_PER_COMPONENT = 8
