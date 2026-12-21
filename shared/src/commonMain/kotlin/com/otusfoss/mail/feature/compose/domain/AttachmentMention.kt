package com.otusfoss.mail.feature.compose.domain

import com.otusfoss.mail.core.messages.domain.Draft

/**
 * The words that promise a file this draft does not carry, as the user wrote them; null when it has
 * a file or promises none. Only the user's own text counts: not the quote, and not the subject of a
 * reply or forward, which repeats the original's.
 */
fun Draft.missingAttachmentMention(): String? {
    if (attachments.isNotEmpty()) return null
    return ownText(body).attachmentMention() ?: subject.takeUnless { it.answersOriginal }?.attachmentMention()
}

/**
 * The first words of this text that say a file comes with it, in any language of
 * [attachmentPhrases], such as "see attached" or "anbei". Every language is tried, since people
 * switch language from one mail to the next and mix them within one.
 */
internal fun String.attachmentMention(): String? {
    // Every language's lookalikes go first: "anexo" is both Spanish and Portuguese, but only one of
    // them has "sem anexo".
    val searched = attachmentPhrases.fold(searchable()) { text, phrases -> phrases.withoutLookalikes(text) }
    return attachmentPhrases
        .mapNotNull { it.promise.find(searched)?.range }
        .minByOrNull { it.first }
        ?.let { substring(it).trim() }
}

/**
 * This text as [AttachmentPhrases] match it: lowercase without accents, a line break for each mark
 * that ends a clause, and a space for anything else that is not part of a word. Each character
 * keeps its place, so a match's range points at the same words in the original.
 */
private fun String.searchable(): String =
    map { char ->
        when {
            char in CLAUSE_ENDS -> CLAUSE_BREAK
            char.isLetterOrDigit() || char.category in combiningMarks -> char.lowercaseChar().withoutAccent()
            else -> ' '
        }
    }.joinToString("")

private fun Char.withoutAccent(): Char = ACCENTED.indexOf(this).let { if (it < 0) this else PLAIN[it] }

/** The vowel signs of Hindi and Arabic, which are part of a word but not letters. */
private val combiningMarks = setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK)

private const val CLAUSE_ENDS = "\n\r.,;:!?。，、；：！？،؛؟।"

/** Each accented letter's plain form stands at the same place in [PLAIN]. */
private const val ACCENTED = "äáàâãåçéèêëíìîïñóòôöõúùûüёأإآ"
private const val PLAIN = "aaaaaaceeeeiiiinooooouuuuеااا"
