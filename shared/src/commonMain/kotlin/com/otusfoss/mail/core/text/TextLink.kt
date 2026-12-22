package com.otusfoss.mail.core.text

/** A web or mail address written out in plain text, at [range], and the [url] it opens. */
data class TextLink(
    val range: IntRange,
    val url: String,
)

/**
 * The web and mail addresses in [text], in order. The punctuation that ends the sentence around an
 * address is not part of it, and neither is a closing bracket it does not open.
 */
fun textLinks(text: String): List<TextLink> =
    ADDRESS
        .findAll(text)
        .map { match ->
            val shown = match.value.withoutSentenceEnd()
            TextLink(match.range.first until match.range.first + shown.length, shown.toUrl())
        }.toList()

private fun String.withoutSentenceEnd(): String {
    val ends = if ('(' in this) SENTENCE_END else "$SENTENCE_END)"
    return trimEnd { it in ends }
}

private fun String.toUrl(): String =
    when {
        startsWith("http", ignoreCase = true) -> this
        startsWith("www.", ignoreCase = true) -> "https://$this"
        else -> "mailto:$this"
    }

/** Every part of a mail address has a most length, so a long run of letters is read in one pass. */
private val ADDRESS =
    Regex(
        """\bhttps?://[^\s<>"]+|\bwww\.[^\s<>"]+|\b[\w.+-]{1,64}@[\w-]{1,63}(?:\.[\w-]{1,63})+""",
        RegexOption.IGNORE_CASE,
    )

private const val SENTENCE_END = ".,;:!?'*_]}"
