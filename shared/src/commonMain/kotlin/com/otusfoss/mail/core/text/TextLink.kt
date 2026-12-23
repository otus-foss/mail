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
            val isMail = match.groupValues[1].isNotEmpty()
            TextLink(match.range.first until match.range.first + shown.length, shown.toUrl(isMail))
        }.toList()

private fun String.withoutSentenceEnd(): String {
    val ends = if ('(' in this) SENTENCE_END else "$SENTENCE_END)"
    return trimEnd { it in ends }
}

private fun String.toUrl(isMail: Boolean): String =
    when {
        isMail -> "mailto:$this"
        startsWith("www.", ignoreCase = true) -> "https://$this"
        else -> this
    }

/**
 * The first group holds a mail address. It is tried before the web addresses, since a mail address
 * can start with `www.` too. Every part of it has a most length, so a long run of letters is read in
 * one pass.
 */
private val ADDRESS =
    Regex(
        """\b([\w.+-]{1,64}@[\w-]{1,63}(?:\.[\w-]{1,63})+)|\bhttps?://[^\s<>"]+|\bwww\.[^\s<>"]+""",
        RegexOption.IGNORE_CASE,
    )

private const val SENTENCE_END = ".,;:!?'*_]}"
