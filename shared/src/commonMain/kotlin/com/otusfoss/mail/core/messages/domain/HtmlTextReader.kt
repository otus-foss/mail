package com.otusfoss.mail.core.messages.domain

/** Maps readable text back to its original HTML without serializing the document again. */
fun interface HtmlTextReader {
    fun read(html: String): HtmlReading
}

interface HtmlReading {
    val text: String
    val protectedRanges: List<IntRange>

    /** Separate source ranges for each text node touched by a visible phrase. */
    fun sourceRanges(phrase: IntRange): List<IntRange>
}
