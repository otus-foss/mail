package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/**
 * Whether the visit a sentence names is the reader's: it speaks to them, or it confirms, reminds or
 * invites, and it does not give the visit to somebody else. [said] is the folded sentence and
 * [written] is the same as the sender wrote it, where "Sie" and "Ihr" differ from "sie" and "ihr".
 */
internal fun isTheReadersVisit(
    said: String,
    written: String,
): Boolean =
    (
        READER.containsMatchIn(said) || FORMAL.containsMatchIn(written) ||
            CONFIRMING.containsMatchIn(said) || SOMEBODY_DOWN.containsMatchIn(said)
    ) && !isSomebodyElses(said, written)

/** Whether the sentence gives what it names to somebody who is not the reader. */
internal fun isSomebodyElses(
    said: String,
    written: String,
): Boolean =
    SOMEBODY_ELSES_THING.containsMatchIn(said) ||
        SOMEBODY_HAS_IT.containsMatchIn(said) ||
        NAMED_POSSESSOR.containsMatchIn(written)

private val READER =
    wholeWords(
        listOf("you", "your", "yours", "you're", "you've", "you'll", "you'd") +
            listOf("dich", "dir", "dein\\p{L}{0,2}", "euch", "euer", "eure\\p{L}?") +
            listOf("du (?:bist|hast|kommst|wirst|kannst|musst)", "(?:bist|hast|kommst) du") +
            listOf("vous", "votre", "vos", "toi", "ton", "ta", "tes", "tu") +
            listOf("tuo", "tua", "tuoi", "tue", "suo", "sua", "vostr\\p{L}", "ti", "vi"),
    )

/** German and Italian address a reader with a capital. */
private val FORMAL = Regex("""(?<![\p{L}])(?:Sie|Ihr|Ihre[mnrs]?|Ihnen|Lei|La (?:aspettiamo|informiamo))(?![\p{L}])""")

/** Openings that confirm, remind or invite, and words that say the booking is settled. */
private val CONFIRMING =
    foldedRegex(
        """(?<![\p{L}])(?:confirm|reminder|remind|reserved|booked|scheduled|invit|bestätig|erinner|gebucht|""" +
            """reserviert|vereinbart|eingeladen|einladung|rappel|convoc|confirmee?|reservee?|conferm|""" +
            """confermat|ricord|promemoria|prenotat|fissat|wir sehen uns)""",
    )

/** "His appointment", "my visit", "mein Termin": somebody else's, the sender's own too. */
private val SOMEBODY_ELSES_THING =
    Regex(
        """(?<![\p{L}])(?:his|her|their|my|mein\p{L}{0,2}|sein[e]?[mnrs]?|mon|ma|mes|son|ses|leurs?|mio|mia)""" +
            """ (?:\p{L}{1,14} ){0,2}(?:${THING_PATTERN})""",
    )

/** "Dad has an appointment", "Anna hat einen Termin", and the sender's own: "I'm booked on". */
private val SOMEBODY_HAS_IT =
    Regex(
        """(?<![\p{L}])(?:(?:he|she|mum|mom|dad|er|elle|""" +
            """lui) (?:has|hat|a|ha)|i(?:'m| am) (?:booked|flying)(?! you)|""" +
            """ich bin (?:gebucht|angemeldet|eingeladen)|je suis (?:inscrit|convoque)\p{L}{0,2})(?![\p{L}])""",
    )

/** "Mr Brown's visit", "Tom's lesson"; not "your dentist's appointment". */
private val NAMED_POSSESSOR =
    Regex(
        """(?<![Yy]our )(?<![\p{L}])(?!(?:Today|Tomorrow|Here|That|It|Let|What|There)')""" +
            """(?:\p{Lu}\p{L}{1,20}|[Mm]um|[Mm]om|[Dd]ad)'s (?:\p{Ll}{1,14} ){0,2}""" +
            """(?:appointment|visit|lesson|class|booking|interview|table|flight|trip)|""" +
            """(?<![\p{L}])\p{Lu}(?<!\bLei |\bSie |\bVous |\bTu )\p{L}{1,20} (?:has (?:a|""" +
            """an|his|her)|hat (?:einen|ein|seine\p{L})|""" +
            """ha (?:il suo|la sua|un)|a (?:son|sa|un|une)) """,
    )
