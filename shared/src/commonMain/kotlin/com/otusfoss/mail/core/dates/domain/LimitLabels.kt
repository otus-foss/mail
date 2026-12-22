package com.otusfoss.mail.core.dates.domain

/*
 * A short label that ends in a word for a limit is a deadline, whatever it names: "Unterlagen bis",
 * "Documents needed by", "À rendre avant le". One of an offer, a delivery, opening hours or validity
 * is none, and neither is one that says who did something.
 */

/** The limit that ends the label before this line's date, or that ends the whole line. */
internal fun DateLine.limitLabelCues(): List<Cue> {
    val label = folded.substring(0, dates.firstOrNull()?.range?.first ?: folded.length).trimEnd(' ', ':', '|', '-')
    val limit =
        LIMIT.find(label)?.takeIf {
            label.length <= LONGEST_LABEL &&
                label.none { it in ".!?,%" } &&
                !NOT_A_LIMIT.containsMatchIn(label) &&
                !SPOKEN.containsMatchIn(label) &&
                !LURES.containsMatchIn(label)
        }
    return listOfNotNull(limit?.let { Cue(DateKind.Due, it.range) })
}

private const val LONGEST_LABEL = 45

/** A label addresses nobody and nobody speaks in it; a sentence that does is read as one. */
private val SPOKEN =
    Regex("""(?<![\p{L}])(?:sie|du|ihr|vous|tu|we|wir|nous|noi|i|ich)(?![\p{L}])""")

private val LIMIT =
    Regex(
        """(?<=\p{L}\p{L} )(?:by|before|no later than|bis(?: spatestens| zum)?|avant le|au plus tard(?: le)?|""" +
            """entro(?: il| e non oltre(?: il)?)?)$""",
    )

private val NOT_A_LIMIT =
    Regex(
        """(?<![\p{L}])(?:""" +
            // Offers, goods on their way, opening hours and validity.
            """offer|angebot|offre|offerta|deal|sale|aktion|promo|rabatt|discount|free|gratis|save|deliver|""" +
            """dispatch|arriv|expected|estimated|liefer|zustell|livr|prevista|open|opening|geoffnet|""" +
            """offnung|ouvert|apert|closed|geschlossen|gesperrt|ferme|chius|valid|gultig|valable|valido|""" +
            """order|bestell|command|ordin|book|buy|use|redeem|einlos|reserved|reserviert|only|nur|seulement|""" +
            // Whoever wants a job or a right may act until then, and need not.
            """apply|bewerb|candidat|opposition|widerspruch|object|""" +
            // Somebody was here, or is away until then.
            """posted|sent|published|written|updated|created|signed|approved|received|paid|issued|""" +
            """reviewed|checked|printed|away|abwesend|urlaub|ferien|holiday|""" +
            // A term or a contract runs until then.
            """laufzeit|vertrag|contract|term|period|zeitraum|miete|lauft|gilt|dauert|runs|lasts|dura|""" +
            """probe|trial|essai|prova)\p{L}{0,12}(?![\p{L}])""",
    )
