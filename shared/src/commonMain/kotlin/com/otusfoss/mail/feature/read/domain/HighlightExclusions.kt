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
                } else if (messageEndsAt(index)) {
                    add(HighlightRange(start, size))
                    break
                } else if (FOOTER.containsMatchIn(content)) {
                    add(HighlightRange(start, start + line.length))
                }
            }
            start += line.length + 1
        }
    }

/** Whether what a person wrote ends before the line at [index], at a sign-off, a notice, or a quoted mail. */
private fun List<String>.messageEndsAt(index: Int): Boolean =
    startsSignature(index) || signsOff(index) || endsMessage(this[index].trim(), getOrNull(index + 1)) ||
        opensQuoteHeader(subList(index, size).asSequence())

/**
 * Whether the line at [index] says goodbye. Thanks at the top of a message, before anything but a
 * greeting, open it instead, unless a name follows.
 */
private fun List<String>.signsOff(index: Int): Boolean {
    if (!SIGN_OFF.matches(this[index].trim().folded())) return false
    val opens = subList(0, index).all { it.isBlank() || it.isGreeting() }
    val next = subList(index + 1, size).firstOrNull(String::isNotBlank)?.trim().orEmpty()
    return !opens || SIGNER.matches(next) || next.wordCount() < MIN_REQUEST_WORDS
}

/** Whether this whole line only addresses the reader, such as "Good morning," or "Hi Dr. Stein,". */
private fun String.isGreeting(): Boolean {
    val line = trim()
    return line.endsWith(',') && line.length <= MAX_GREETING && line.wordCount() <= GREETING_WORDS &&
        line.folded().let { !CONDITION.containsMatchIn(it) && !DEADLINE.containsMatchIn(it) }
}

/** Where the greeting at the top of this text ends, or 0 without one. */
internal fun String.greetingEnd(): Int {
    val line = lineSequence().firstOrNull(String::isNotBlank)?.takeIf { it.isGreeting() } ?: return 0
    return indexOf(line) + line.length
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
private const val MAX_GREETING = 48
private const val GREETING_WORDS = 6
private const val MIN_REQUEST_WORDS = 3
private val SIGNER = Regex("""\p{Lu}[\p{Ll}’'-]+(?:(?: (?:and|und|et|e))? \p{Lu}[\p{Ll}’'-]+){0,2}""")

private fun endsMessage(
    line: String,
    next: String?,
): Boolean {
    if (line.isEmpty()) return false
    val closing = SEPARATOR.matches(line) || ORIGINAL.matches(line)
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
