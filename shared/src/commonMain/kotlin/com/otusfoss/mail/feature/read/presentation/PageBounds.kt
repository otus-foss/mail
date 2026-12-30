package com.otusfoss.mail.feature.read.presentation

import androidx.compose.ui.unit.IntSize
import kotlin.math.sqrt

// What a file from mail may ask of the file viewer, on every platform that reads one.

/** Pages past this are not shown. */
const val MAX_PAGES = 10_000

/** The longest side of a bitmap. */
const val MAX_SIDE = 4096

/** About 33 MB, more than the pixels of any phone or tablet screen. */
const val MAX_PAGE_PIXELS = 1 shl 23

private const val MAX_RATIO = 100f

/** [ratio], width divided by height, kept to what can be laid out; a page without one is square. */
fun pageRatio(ratio: Float): Float =
    if (ratio > 0f && ratio.isFinite()) ratio.coerceIn(1 / MAX_RATIO, MAX_RATIO) else 1f

/** This size, shrunk in its own shape until one bitmap may hold it; null when it is empty. */
fun IntSize.boundedForBitmap(): IntSize? {
    if (width <= 0 || height <= 0) return null
    val scale =
        minOf(1f, MAX_SIDE.toFloat() / maxOf(width, height), sqrt(MAX_PAGE_PIXELS / (width.toFloat() * height)))
    return IntSize((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
}
