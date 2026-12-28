package com.otusfoss.mail.core.messages.domain.quotes

import com.otusfoss.core.text.findAllWithOneMatcher

/**
 * Who wrote a quoted message and when, read from the line above the quote. [date] is as written,
 * or the day and month, such as "10 Oct", when it reads as a date; [fullDate] adds the year and the
 * time, such as "10 Oct 2026, 17:50". [address] is null when the line names none.
 */
data class QuoteHeader(
    val name: String,
    val address: String?,
    val date: String?,
    val fullDate: String? = date,
) {
    /**
     * Whether it names a sender's address or a date, as a mail app's line does. A sentence such as
     * "On the order form I wrote:" reads like a header and names neither.
     */
    internal val namesMessage: Boolean get() = address != null || date?.any(Char::isDigit) == true
}

/**
 * The header in an attribution line, "On <date>, <name> wrote:" as Apple Mail and Thunderbird
 * write it, "On <date> at <time> <name> <address> wrote:" as Gmail does, German
 * "Am <date> schrieb <name>:", French "Le <date>, <name> a écrit :", Italian
 * "Il <date> <name> ha scritto:", or "<name> <address> wrote:" without a date. A French or Italian
 * one needs a year or a time, or "Il mio capo ha scritto:" would be one. Null for any other line,
 * and for one longer than [MAX_ATTRIBUTION_LENGTH], which is message text rather than a header.
 */
internal fun attributionHeader(line: String): QuoteHeader? {
    // Every form ends in a colon, and most lines of a mail don't, so those cost no pattern.
    val text =
        line
            .takeIf { it.trimEnd().endsWith(':') }
            ?.trim()
            ?.replace(SPACES, " ")
            ?.takeIf { it.length <= MAX_ATTRIBUTION_LENGTH }
            ?: return null
    val dated = ENGLISH.matchEntire(text) ?: FRENCH.matchEntire(text) ?: ITALIAN.matchEntire(text)
    return dated?.let { dateThenPerson(it.groupValues[1]) }
        ?: germanHeader(text)
        ?: UNDATED.matchEntire(text)?.let { person(it.groupValues[1], date = null) }
}

/**
 * The attribution header at line [index] and how many lines it takes, which mail apps wrap over two;
 * null when none starts there. A second line that is a whole attribution of its own keeps an undated
 * pair apart, so the sender's last sentence does not become part of the quoted name.
 */
internal fun List<String>.attributionAt(index: Int): Pair<QuoteHeader, Int>? {
    val line = this[index].trim()
    val next = getOrNull(index + 1)?.trim()?.takeIf { line.isNotEmpty() }
    val whole = next != null && !next.startsWith('<') && attributionHeader(next) != null
    return attributionHeader(line)?.let { it to 1 }
        ?: next
            ?.let { attributionHeader("$line $it") }
            ?.takeUnless { whole && it.date == null }
            ?.let { it to 2 }
}

private fun germanHeader(text: String): QuoteHeader? =
    GERMAN.matchEntire(text)?.let { match ->
        val date = match.groupValues[1].replace(GERMAN_TIME, "")
        person(match.groupValues[2], date)
    }

/**
 * The header in the fields Outlook writes above a quote, "From:" and "Sent:" or "Date:" lines,
 * also in German, French, and Italian. Null without a From line and a second field, since a lone
 * "De :" or "Da:" is more often a word of the message.
 */
internal fun fieldsHeader(lines: List<String>): QuoteHeader? {
    val fields =
        lines
            .mapNotNull { FIELD.matchEntire(it.trim()) }
            .associate { it.groupValues[1].lowercase() to it.groupValues[2].trim() }
    val from = FROM_FIELDS.firstNotNullOfOrNull(fields::get).takeIf { fields.size >= FEWEST_FIELDS }
    return from?.let { person(it, DATE_FIELDS.firstNotNullOfOrNull(fields::get)) }
}

/**
 * Whether [lines] open with the header of a quoted message: a From line, and among the fields under
 * it one that says when it was sent. A "Date:" line says so only beside a subject line. An
 * invoice's "From:", "To:" and "Subject:", and a ticket's "From:", "To:" and "Date:", open none.
 */
internal fun opensQuoteHeader(lines: Sequence<String>): Boolean {
    if (lines.firstOrNull()?.fieldName() !in FROM_FIELDS) return false
    val names =
        lines
            .filter { it.isNotBlank() }
            .take(MOST_FIELDS)
            .map { it.fieldName() }
            .takeWhile { it != null }
            .toSet()
    return names.any { it in SENT_FIELDS } || (names.any { it in DAY_FIELDS } && names.any { it in SUBJECT_FIELDS })
}

private fun String.fieldName(): String? =
    // A field has a colon, and most lines of a mail don't, so those cost no pattern.
    takeIf { ':' in it }
        ?.let { FIELD.matchEntire(it.trim()) }
        ?.groupValues
        ?.get(1)
        ?.lowercase()

/** Whether [line] is a field such as "From: Ada", the kind Outlook writes above a quote. */
internal fun isHeaderField(line: String): Boolean = FIELD.matches(line.trim())

private fun dateThenPerson(text: String): QuoteHeader {
    val address = ADDRESS.findAllWithOneMatcher(text).lastOrNull()
    val beforeAddress = address?.let { text.substring(0, it.range.first) } ?: text
    val time = TIME.findAllWithOneMatcher(beforeAddress).lastOrNull()
    val (date, name) =
        when {
            time != null -> beforeAddress.splitAt(time.range.last + 1)
            beforeAddress.contains(',') -> beforeAddress.splitAt(beforeAddress.lastIndexOf(',') + 1)
            else -> "" to beforeAddress
        }
    val person = name.replace(ZONE, "") + (address?.value ?: "")
    return person(person, date)
}

private fun String.splitAt(index: Int): Pair<String, String> = substring(0, index) to substring(index)

/** A person written as "Name <address>", "Name [mailto:address]", or an address alone. */
private fun person(
    written: String,
    date: String?,
): QuoteHeader {
    val address = (ADDRESS.find(written) ?: MAILTO.find(written))?.groupValues?.get(1)
    val name =
        written
            .replace(ADDRESS, "")
            .replace(MAILTO, "")
            .trim(' ', ',', '"', '\'')
    val bare = name.takeIf { '@' in it }
    val writtenDate =
        date
            ?.trim(' ', ',')
            ?.removeSuffix(" at")
            ?.ifBlank { null }
    return QuoteHeader(
        name = name.ifBlank { address.orEmpty() },
        address = address ?: bare,
        date = writtenDate?.let(::dateLabel),
        fullDate = writtenDate?.let(::fullDateLabel),
    )
}

private val SPACES = Regex("""[\s\u00A0\u202F]+""")
private val ENGLISH = Regex("""^On (.+?),? wrote:$""")
private const val HAS_A_DATE = """(?=.*(?:\d{4}|\d{1,2}[:h.]\d\d))"""
private val FRENCH = Regex("""^Le $HAS_A_DATE(.+?),? a écrit ?:$""")
private val ITALIAN = Regex("""^Il $HAS_A_DATE(?:giorno )?(.+?),? ha scritto ?:$""")

/** A name of a few words before the address, so a sentence that quotes someone is not one. */
private val UNDATED = Regex("""^((?:[^<>:\s]+ ){0,6}<[^<>\s@]+@[^<>\s]+>) wrote:$""")
private val GERMAN = Regex("""^Am (.+?) schrieb (.+?):$""")
private val GERMAN_TIME = Regex(""",? um \d{1,2}:\d{2}.*$""")

/** French puts a space, often one that does not break, before the colon. */
private val FIELD =
    Regex(
        """^(From|Von|De|Da|Sent|Date|Gesendet|Datum|Envoyé|Inviato|To|An|À|A|Cc|Subject|Betreff|Objet|Oggetto)""" +
            """[ \u00A0\u202F]*:\s*(.*)$""",
    )
private val FROM_FIELDS = listOf("from", "von", "de", "da")
private val DATE_FIELDS = listOf("sent", "date", "gesendet", "datum", "envoyé", "inviato")
private const val FEWEST_FIELDS = 2
private const val MOST_FIELDS = 8
private val SENT_FIELDS = setOf("sent", "gesendet", "envoyé", "inviato")
private val DAY_FIELDS = setOf("date", "datum")
private val SUBJECT_FIELDS = setOf("subject", "betreff", "objet", "oggetto")

/** One `@` splits the address, so a run of them is not tried at every one. */
private val ADDRESS = Regex("""<([^<>\s@]+@[^<>\s]+)>""")

/** Stops at the next `[`, so a run of unfinished ones is not searched again from each. */
private val MAILTO = Regex("""\[mailto:([^\[\]\s]+)]""")

/** Longer than any real attribution line, which names a date, a person, and an address. */
private const val MAX_ATTRIBUTION_LENGTH = 1_000
private val ZONE = Regex("""^\s*(?:[+-]\d{4}(?:\s*\([A-Z]{2,5}\))?|\([A-Z]{2,5}\)|UTC|GMT)(?=[\s,])""")
