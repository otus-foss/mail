package com.otusfoss.mail.feature.read.presentation

import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

/** What the viewer can read. */
internal enum class FileKind { Pdf, Image }

/** What the first bytes of the file at [path] say it is; null for anything else, or when unreadable. */
internal fun fileKind(path: String): FileKind? =
    try {
        fileKind(fileHeader(path))
    } catch (_: IOException) {
        null
    }

/**
 * The same from [header], the bytes a file starts with. Only these image formats reach ImageIO, which
 * has many more decoders than a mailed picture needs.
 */
internal fun fileKind(header: ByteArray): FileKind? {
    // One character per byte, so signatures compare as text.
    val text = CharArray(header.size) { (header[it].toInt() and BYTE_MASK).toChar() }.concatToString()
    val image =
        IMAGE_SIGNATURES.any(text::startsWith) ||
            (text.startsWith("RIFF") && text.startsWith("WEBP", RIFF_TYPE_AT)) ||
            (text.startsWith("ftyp", BOX_TYPE_AT) && HEIF_BRANDS.any { text.startsWith(it, BRAND_AT) })
    // Readers accept bytes before a PDF's header, so it is looked for in all of the start.
    return when {
        image -> FileKind.Image
        "%PDF-" in text -> FileKind.Pdf
        else -> null
    }
}

private fun fileHeader(path: String): ByteArray =
    SystemFileSystem.source(Path(path)).use { file ->
        val header = Buffer()
        while (header.size < HEADER_BYTES) {
            if (file.readAtMostTo(header, HEADER_BYTES - header.size) == -1L) break
        }
        header.readByteArray()
    }

private const val HEADER_BYTES = 1024L
private const val BYTE_MASK = 0xFF

/** JPEG, PNG, GIF, BMP, and both byte orders of TIFF. */
private val IMAGE_SIGNATURES =
    listOf("\u00FF\u00D8\u00FF", "\u0089PNG\r\n\u001A\n", "GIF87a", "GIF89a", "BM", "II*\u0000", "MM\u0000*")

private const val RIFF_TYPE_AT = 8
private const val BOX_TYPE_AT = 4
private const val BRAND_AT = 8

/** HEIC and AVIF photos. */
private val HEIF_BRANDS = listOf("heic", "heix", "hevc", "heim", "heis", "mif1", "msf1", "avif", "avis")
