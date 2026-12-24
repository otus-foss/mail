package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * A short label that ends in a word for a limit is a deadline, whatever it names: "Unterlagen bis",
 * "Documents needed by", "À rendre avant le". It has a word or two before the limit, or a colon after
 * it, which a sentence has not. One of an offer, a delivery, opening hours or validity is none, and
 * neither is one that says who did something.
 */

/** The limit that ends the label before this line's date, or that ends the whole line. */
internal fun DateLine.limitLabelCues(): List<Cue> {
    val date = dates.firstOrNull()
    val label = folded.substring(0, date?.range?.first ?: folded.length).trimEnd(' ', ':', '|', '-')
    val colon = hasColonAfter(folded.indexOf(label).let { it until it + label.length })
    val limit =
        LIMIT.find(label)?.takeIf {
            (colon || label.substring(0, it.range.first).trim().count(' '::equals) < MOST_SPACES) &&
                (date == null || isFollowedByItsTimeOnly(date)) &&
                label.length <= LONGEST_LABEL &&
                label.none { it in ".!?,%" } &&
                !NOT_A_LIMIT.containsMatchIn(label) &&
                !FREE_TO_CANCEL.containsMatchIn(label) &&
                !SPOKEN.containsMatchIn(label) &&
                !LURES.containsMatchIn(label)
        }
    return listOfNotNull(limit?.let { Cue(DateKind.Due, it.range) })
}

/** A label's value is a date with its time; "bis 1. Juni gültig" goes on and is a sentence. */
private fun DateLine.isFollowedByItsTimeOnly(date: WrittenDate): Boolean {
    val end = timeAfter(date.range.last)?.end ?: (date.range.last + 1)
    return folded.substring(end).all { it in " .,;|*-()" }
}

private const val LONGEST_LABEL = 45
private const val MOST_SPACES = 2

/** A label addresses nobody and nobody speaks in it; a sentence that does is read as one. */
private val SPOKEN =
    Regex(
        """(?<![\p{L}])(?:sie|du|ihr|vous|tu|we|wir|nous|noi|""" +
            """i|ich|is|are|ist|sind|est|sont|wird|will|va|\p{L}{2,12}iamo)(?![\p{L}])""",
    )

private val LIMIT =
    foldedRegex(
        """(?<=\p{L}\p{L} )(?:by|before|no later than|bis(?: spatestens| zum)?|avant le|au plus tard(?: le)?|""" +
            """entro(?: il| e non oltre(?: il)?)?)$|^(?:à rendre le|due back)$""",
    )

private val NOT_A_LIMIT =
    foldedRegex(
        """(?<![\p{L}])(?:""" +
            // Offers, goods on their way, opening hours and validity.
            """offer|angebot|offre|offerta|deal|sale|aktion|promo|rabatt|discount|free|gratis|save|deliver|""" +
            """dispatch|arriv|expected|estimated|liefer|zustell|livr|prevista|open|opening|geöffnet|""" +
            """öffnung|ouvert|apert|closed|geschlossen|gesperrt|ferme|chius|valid|gültig|valable|valido|""" +
            """order|bestell|command|ordin|book|buy|use|redeem|einlös|reserved|reserviert|only|nur|seulement|""" +
            // Whoever wants a job or a right may act until then, and need not.
            """apply|bewerb|candidat|opposition|widerspruch|object|""" +
            // Somebody was here, or is away until then.
            """posted|sent|published|written|updated|created|signed|approved|received|paid|issued|""" +
            """reviewed|checked|printed|away|abwesend|urlaub|ferien|holiday|""" +
            // A term or a contract runs until then.
            """laufzeit|vertrag|contract|term|period|zeitraum|miete|läuft|gilt|dauert|runs|lasts|dura|""" +
            """probe|trial|essai|prova)\p{L}{0,12}(?![\p{L}])""",
    )
