package com.otusfoss.mail.feature.read.domain

import com.otusfoss.mail.core.messages.domain.quotes.ORIGINAL
import com.otusfoss.mail.core.messages.domain.quotes.attributionHeader
import com.otusfoss.mail.core.messages.domain.quotes.isMarked
import com.otusfoss.mail.core.messages.domain.quotes.opensQuoteHeader
import com.otusfoss.mail.core.text.folded

internal fun List<String>.exclusions(size: Int): List<HighlightRange> =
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

private fun List<String>.startsSignature(index: Int): Boolean {
    if (index < 2 || this[index - 1].isNotBlank()) return false
    val name = this[index].trim()
    val role = getOrNull(index + 1)?.trim().orEmpty()
    val ends = getOrNull(index + 2).isNullOrBlank() || getOrNull(index + SIGNATURE_LINES).isNullOrBlank()
    val title =
        role.length in 2..MAX_ROLE && role.none { it in "!?." || it.isDigit() } && role.wordCount() <= ROLE_WORDS
    return name.length in 2..MAX_NAME && SIGNER.matches(name) && title && ends
}

private const val SIGNATURE_LINES = 3
private const val MAX_NAME = 48
private const val MAX_ROLE = 65
private const val ROLE_WORDS = 8
private val SIGNER = Regex("""\p{Lu}[\p{Ll}’'-]+(?:(?: (?:and|und|et|e))? \p{Lu}[\p{Ll}’'-]+){0,2}""")

private fun endsMessage(
    line: String,
    next: String?,
): Boolean {
    if (line.isEmpty()) return false
    val closing = SEPARATOR.matches(line) || ORIGINAL.matches(line) || SIGN_OFF.matches(line.folded())
    return closing || FOOTER_START.containsMatchIn(line) || attributionHeader(line) != null ||
        (next != null && next.trimEnd().endsWith(':') && attributionHeader("$line ${next.trim()}") != null)
}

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
