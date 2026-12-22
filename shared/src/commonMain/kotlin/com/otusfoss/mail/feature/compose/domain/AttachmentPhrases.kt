package com.otusfoss.mail.feature.compose.domain

/**
 * How one language says that a file comes with the message ([promises]), and wording that looks the
 * same but speaks of no file of the sender's, such as "your attachment" or "nothing attached"
 * ([lookalikes]). Both are regular expressions over text in lowercase, without accents or
 * punctuation. A space matches one or more spaces, `\S+` is any word, `\n` is the mark after an
 * abbreviation such as "s.", and [CLAUSE_END] is the end of a clause. An expression matches whole
 * words, unless the language is not [spaced].
 */
internal class AttachmentPhrases(
    promises: List<String>,
    lookalikes: List<String>,
    private val spaced: Boolean = true,
) {
    val promise = anyOf(promises)

    private val lookalike = anyOf(lookalikes)

    /** [text] with each lookalike blanked out by clause breaks, which keep the other words in place. */
    fun withoutLookalikes(text: String): String =
        lookalike.replace(text) { CLAUSE_BREAK.toString().repeat(it.value.length) }

    private fun anyOf(expressions: List<String>): Regex {
        val any = expressions.joinToString("|").replace(" ", " +")
        return Regex(if (spaced) "(?<!\\S)(?:$any)(?!\\S)" else any)
    }
}

/** What stands between two clauses in the text the phrases match. */
internal const val CLAUSE_BREAK = '\n'

/** The end of a clause, for verbs whose last part comes there, as in "ich hänge die Datei an". */
internal const val CLAUSE_END = "(?=( )?(\\n|$))"

/** The languages Write understands. To add one, write its phrases and list them here. */
internal val attachmentPhrases: List<AttachmentPhrases> =
    listOf(
        englishAttachments,
        germanAttachments,
        dutchAttachments,
        frenchAttachments,
        italianAttachments,
        spanishAttachments,
        portugueseAttachments,
        russianAttachments,
        arabicAttachments,
        hindiAttachments,
        chineseAttachments,
        japaneseAttachments,
    )
