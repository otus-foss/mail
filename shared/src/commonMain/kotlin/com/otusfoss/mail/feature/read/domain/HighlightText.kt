package com.otusfoss.mail.feature.read.domain

import com.otusfoss.mail.core.messages.domain.quotes.ORIGINAL
import com.otusfoss.mail.core.messages.domain.quotes.attributionHeader
import com.otusfoss.mail.core.messages.domain.quotes.isMarked
import com.otusfoss.mail.core.messages.domain.quotes.opensQuoteHeader
import com.otusfoss.mail.core.text.folded
import kotlinx.coroutines.yield

internal const val HIGHLIGHT_TEXT_LIMIT = 16_384
private const val MAX_RANGES = 256
private const val MAX_LINES = 512
private const val MAX_LINE_LENGTH = 4096
private const val MAX_SENTENCES = 512

internal data class HighlightText(
    val words: Int,
    val sentences: List<HighlightRange>,
)

internal suspend fun HighlightBody.prepareText(): HighlightText? {
    if (text.length > HIGHLIGHT_TEXT_LIMIT || !text.isWellFormed()) return null
    if (!valid(excluded) || !valid(links) || !valid(emphasis)) return null
    val lines = text.split('\n')
    if (lines.size > MAX_LINES || lines.any { it.length > MAX_LINE_LENGTH }) return null
    val active = copy(excluded = (excluded + lines.exclusions(text.length)).distinct())
    if (active.excluded.size > MAX_RANGES) return null
    var start = 0
    var words = 0
    val sentences = mutableListOf<HighlightRange>()
    for ((index, line) in lines.withIndex()) {
        if (index % 16 == 0) yield()
        if (line.isNotBlank()) {
            val (count, ranges) = active.readLine(start, line)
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
    if (lines.size > MAX_LINES || lines.any { it.length > MAX_LINE_LENGTH }) return listOf(HighlightRange(0, length))
    return lines.exclusions(length)
}

private fun List<String>.exclusions(size: Int): List<HighlightRange> =
    buildList {
        var start = 0
        for ((index, line) in this@exclusions.withIndex()) {
            val content = line.trim()
            if (content.isNotEmpty()) {
                if (line.isMarked()) {
                    add(HighlightRange(start, start + line.length))
                } else if (startsSignature(index) || endsMessage(content, this@exclusions.getOrNull(index + 1)) ||
                    opensQuoteHeader(this@exclusions.subList(index, this@exclusions.size).asSequence())
                ) {
                    add(HighlightRange(start, size))
                    break
                } else if (FOOTER.containsMatchIn(content)) {
                    add(HighlightRange(start, start + line.length))
                }
            }
            start += line.length + 1
        }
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
        if (text[at].isLetterOrDigit()) return range
        at++
    }
    while (at < range.endExclusive && text[at].isWhitespace()) at++
    return if (at < range.endExclusive) range.copy(start = at) else range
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

private fun List<String>.startsSignature(index: Int): Boolean {
    if (index < 2 || this[index - 1].isNotBlank()) return false
    val name = this[index].trim()
    if (name.length !in 2..48 || !SIGNER.matches(name)) return false
    val role = getOrNull(index + 1)?.trim() ?: return false
    if (role.length !in 2..65 || role.any { it in "!?." || it.isDigit() } || role.wordCount() > 8) return false
    return getOrNull(index + 2).isNullOrBlank() || getOrNull(index + 3).isNullOrBlank()
}

private val SIGNER = Regex("""\p{Lu}[\p{Ll}’'-]+(?:(?: (?:and|und|et|e))? \p{Lu}[\p{Ll}’'-]+){0,2}""")

private fun endsMessage(
    line: String,
    next: String?,
): Boolean {
    if (line.isEmpty()) return false
    if (SEPARATOR.matches(line) || ORIGINAL.matches(line) || SIGN_OFF.matches(line.folded())) return true
    if (FOOTER_START.containsMatchIn(line)) return true
    if (attributionHeader(line) != null) return true
    return next != null && next.trimEnd().endsWith(':') && attributionHeader("$line ${next.trim()}") != null
}

private fun sentenceRanges(
    line: String,
    offset: Int,
): List<HighlightRange> =
    buildList {
        var start = 0
        for (index in line.indices) {
            if (index < start || line[index].isWhitespace()) continue
            while (line[start].isWhitespace()) start++
            if (index != line.lastIndex && !line.endsSentence(index)) continue
            val end = index + 1
            add(HighlightRange(offset + start, offset + end))
            start = end
        }
        while (start < line.length && line[start].isWhitespace()) start++
        if (start < line.length) add(HighlightRange(offset + start, offset + line.trimEnd().length))
    }

private fun String.endsSentence(at: Int): Boolean {
    if (this[at] !in ".!?。！？" || !this[at + 1].isWhitespace()) return false
    if (this[at] != '.') return true
    if (getOrNull(at - 1)?.isDigit() == true && MONTH.containsMatchIn(substring(at + 1, minOf(length, at + 15)))) {
        return false
    }
    val prefix = substring(maxOf(0, at - 5), at).substringAfterLast(' ').lowercase()
    if (prefix in ABBREVIATIONS) return false
    if (prefix.length > 1) return true
    val context = substring(maxOf(0, at - 24), at)
    return SHORT_END.containsMatchIn(context) && getOrNull(at + 2)?.isUpperCase() == true
}

private val SHORT_END =
    Regex(
        """(?:\d\s*[hHmM]|\b(?:room|raum|gate|quai|salle|binario|guichet|steig)\s+[\dA-Z])$""",
        RegexOption.IGNORE_CASE,
    )

private val MONTH =
    Regex("""^\s*(?:jan|feb|mar|mär|mai|may|apr|jun|jul|aug|sep|oct|okt|nov|dez|dec)""", RegexOption.IGNORE_CASE)

private val ABBREVIATIONS = setOf("dr", "mr", "ms", "mrs", "prof", "e.g", "i.e", "z.b", "bzw", "nr", "ca")
private val SEPARATOR = Regex("""(?:-{2,}|_{3,}|—|–)""")
private val FOOTER_START =
    Regex(
        """^(?:replies to this (?:mailbox|email)|you are on the .{1,40} list|this message went to all |""" +
            """sent from my |gesendet von |envoyé de mon |inviato da |confidentiality notice|""" +
            """this (?:email|message) (?:and its attachments )?is confidential|""" +
            """(?:begin )?forwarded message|""" +
            """weitergeleitete nachricht|message transf[ée]r[ée]|messaggio inoltrato|""" +
            """-{2,}\s*forwarded message|you (?:are receiving|received) this (?:email|message))""",
        RegexOption.IGNORE_CASE,
    )
private val SIGN_OFF =
    Regex(
        """(?:best regards|kind regards|regards|sincerely|cheers|best wishes|""" +
            """warm regards|many thanks|best|thanks|yours(?: sincerely| faithfully)?|""" +
            """danke und gruss|lieben dank|herzliche grusse|freundliche grusse|""" +
            """mit freundlichen grussen|viele grusse|liebe grusse|beste grusse|""" +
            """mit freundlichen grußen|liebe gruße|viele gruße|beste gruße|""" +
            """(?:bonne|belle) (?:journee|soiree)|merci beaucoup|(?:bien )?cordialement|""" +
            """bien a vous|salutations|cordiali saluti|distinti saluti|un saluto)[,.! ]*""",
    )
private val FOOTER =
    Regex(
        """(?:unsubscribe|abbestellen|abmelden|desabonn|désabonn|annulla iscrizione|privacy policy|""" +
            """view (?:this )?email in|sent from my |gesendet von |envoyé de mon |inviato da |""" +
            """(?:replies to this|antworten auf diese|this message went to|you are on the)(?: |$)|""" +
            """manage preferences|please consider the environment|this (?:email|message) is confidential)""",
        RegexOption.IGNORE_CASE,
    )
