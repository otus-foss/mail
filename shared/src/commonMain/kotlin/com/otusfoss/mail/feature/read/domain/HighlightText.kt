package com.otusfoss.mail.feature.read.domain

import kotlinx.coroutines.yield

internal const val HIGHLIGHT_TEXT_LIMIT = 16_384
internal const val YIELD_INTERVAL = 16
private const val MAX_RANGES = 256
private const val MAX_LINES = 512
private const val MAX_LINE_LENGTH = 4096
private const val MAX_SENTENCES = 512

internal data class HighlightText(
    val words: Int,
    val sentences: List<HighlightRange>,
)

internal suspend fun HighlightBody.prepareText(): HighlightText? {
    val validText = text.length <= HIGHLIGHT_TEXT_LIMIT && text.isWellFormed()
    if (!validText || !listOf(excluded, links, emphasis).all(::valid)) return null
    val lines = text.split('\n')
    return if (lines.tooLong()) null else readLines(lines)
}

private fun List<String>.tooLong() = size > MAX_LINES || any { it.length > MAX_LINE_LENGTH }

private suspend fun HighlightBody.readLines(lines: List<String>): HighlightText? {
    val active = copy(excluded = (excluded + lines.exclusions(text.length)).distinct())
    if (active.excluded.size > MAX_RANGES) return null
    return active.collectSentences(lines)
}

private suspend fun HighlightBody.collectSentences(lines: List<String>): HighlightText? {
    var start = 0
    var words = 0
    val sentences = mutableListOf<HighlightRange>()
    for ((index, line) in lines.withIndex()) {
        if (index % YIELD_INTERVAL == 0) yield()
        if (line.isNotBlank()) {
            val (count, ranges) = readLine(start, line)
            words += count
            sentences += ranges
            if (sentences.size > MAX_SENTENCES) return null
        }
        start += line.length + 1
    }
    return HighlightText(words, sentences)
}

internal fun String.highlightExclusions(): List<HighlightRange> {
    if (length > HIGHLIGHT_TEXT_LIMIT) return listOf(HighlightRange(0, length))
    val lines = split('\n')
    return if (lines.tooLong()) listOf(HighlightRange(0, length)) else lines.exclusions(length)
}

private fun HighlightBody.readLine(
    start: Int,
    line: String,
): HighlightText {
    val end = start + line.length
    val masked = excluded.filter { it.start < end && it.endExclusive > start }
    if (masked.any { it.start <= start && it.endExclusive >= end }) return HighlightText(0, emptyList())
    val visible =
        if (masked.isEmpty()) {
            line
        } else {
            val chars = line.toCharArray()
            masked.forEach { chars.fill(' ', maxOf(0, it.start - start), minOf(chars.size, it.endExclusive - start)) }
            chars.concatToString()
        }
    val ranges =
        sentenceRanges(line, start).map(::withoutBullet).filter { range ->
            masked.none(range::overlaps) && links.none(range::overlaps)
        }
    return HighlightText(visible.wordCount(), ranges)
}

private fun HighlightBody.withoutBullet(range: HighlightRange): HighlightRange {
    val first = text[range.start]
    if (!first.isHighSurrogate() && first !in "•*-") return range
    var at = range.start
    while (at < range.endExclusive && !text[at].isWhitespace()) {
        if (text[at].isLetterOrDigit()) break
        at++
    }
    val bullet = at < range.endExclusive && text[at].isWhitespace()
    while (at < range.endExclusive && text[at].isWhitespace()) at++
    return if (bullet && at < range.endExclusive) range.copy(start = at) else range
}

internal fun HighlightRange.overlaps(other: HighlightRange): Boolean =
    start < other.endExclusive && endExclusive > other.start

private fun HighlightBody.valid(ranges: List<HighlightRange>): Boolean =
    ranges.size <= MAX_RANGES &&
        ranges.all {
            it.start in 0 until it.endExclusive && it.endExclusive <= text.length &&
                !text[it.start].isLowSurrogate() && !text[it.endExclusive - 1].isHighSurrogate()
        }

private fun String.isWellFormed(): Boolean =
    indices.all { index ->
        when {
            this[index].isHighSurrogate() -> getOrNull(index + 1)?.isLowSurrogate() == true
            this[index].isLowSurrogate() -> getOrNull(index - 1)?.isHighSurrogate() == true
            else -> true
        }
    }
