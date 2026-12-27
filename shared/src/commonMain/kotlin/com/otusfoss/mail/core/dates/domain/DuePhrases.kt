package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.overlappingWords
import com.otusfoss.mail.core.text.wholeWords
import com.otusfoss.mail.core.text.wordsBefore

/** A word for what is due and a word for the limit make a phrase together, whichever they are. */
private val PAIRS =
    listOf(
        listOf("due", "payable", "to be paid", "to be received") to
            listOf("no later than", "not later than", "on or before", "before"),
        listOf("zahlbar", "fällig", "zu zahlen", "zu bezahlen", "zu begleichen", "zu überweisen") to
            listOf("bis spätestens", "spätestens bis", "spätestens am"),
        listOf("à payer", "à régler", "payable", "exigible") to listOf("au plus tard le", "avant le", "jusqu'au"),
        listOf("da pagare", "pagabile", "da versare", "da saldare") to listOf("entro il", "entro e non oltre"),
    ).flatMap { (words, limits) -> words.flatMap { word -> limits.map { "$word $it" } } }

/** The same pairs, which by themselves say nothing of what is due. */
internal val BARE_PAIRS = wholeWords(PAIRS)

private val DUE =
    overlappingWords(
        listOf("due", "due on", "due by", "due date", "is due", "payment due", "amount due", "balance due") +
            listOf("due back", "due back on", "due back by", "à rendre avant le", "da restituire entro") +
            listOf("due on or before") +
            listOf("payable by", "payable on") +
            listOf("deadline", "submission deadline") +
            listOf("zahlbar bis", "zahlbar am", "zu zahlen bis", "zu bezahlen bis", "zu begleichen bis") +
            listOf("zu überweisen bis", "fällig am", "fällig bis", "fällig per", "fällig zum", "fälligkeit") +
            listOf(
                "fälligkeitsdatum",
                "fälligkeitstermin",
                "zahlungsfrist",
                "zahlungsziel",
                "zahlungstermin",
                "zahlung bis",
            ) +
            listOf("frist", "abgabefrist", "abgabetermin") +
            listOf("einsendeschluss", "anmeldeschluss", "einreiche?frist", "rückmeldung bis", "antwort bis") +
            listOf("à payer avant le", "à payer au plus tard le", "à payer jusqu'au", "à régler avant le") +
            listOf("à régler au plus tard le", "à régler jusqu'au", "payable avant le", "payable jusqu'au") +
            listOf("payable au plus tard le", "exigible le", "date limite") +
            listOf("est dû le", "est due le", "sera dû le", "sont dus le") +
            listOf("date limite de paiement", "date limite de réponse", "date limite d'inscription") +
            listOf("délai de paiement", "date limite de remise") +
            listOf("da pagare entro", "pagabile entro", "pagamento entro", "termine di pagamento") +
            listOf("termine ultimo", "last day to pay", "action required by", "réponse souhaitée avant le") +
            listOf("rückgabe bis", "rückgabedatum", "leihfrist am", "leihfrist bis") +
            PAIRS,
    )

/** "fällig" alone needs a colon, or its date right after it. */
private val WITH_COLON = overlappingWords(listOf("fällig"))
private val LABELS = overlappingWords(listOf("échéance"))

/** A contract's end is worded like a bill's due day, so these need a word about a bill. */
private val ENDS =
    overlappingWords(
        listOf("date d'échéance", "date d'échéance de la facture", "arrive à échéance le", "scadenza pagamento") +
            listOf("data di scadenza della fattura"),
    )

/** "The deadline to enroll is", with what to do by then between. */
private val DEADLINE_TO = overlappingWords(listOf("deadline to", "deadline for"))
private val IS = overlappingWords(listOf("is"))

/** "Dernier délai pour nous transmettre vos pièces : le", with what to send between. */
private val LAST_DAY_TO = overlappingWords(listOf("dernier délai pour", "date limite pour"))
private val ITS_COLON = Regex("""(?=( ?:))""")
private val OTHER_PART =
    Regex("""[;.!?%]|(?<![\p{L}])(?:profit|command|reserv|réserv|gagn|particip|vot|benefic|bénéfic|achet)""")

/** "You have until … to pay": the verb behind the date says what is due by then. */
private val UNTIL =
    overlappingWords(
        listOf("you have until", "you've got until", "vous avez jusqu'au", "tu as jusqu'au", "hai tempo fino al") +
            listOf("avete tempo fino al", "sie haben bis(?: zum)?", "du hast bis(?: zum)?", "ihr habt bis(?: zum)?"),
    )
private val UNTIL_WHAT =
    Regex(
        """(?: (?:at|um|alle) [\d:.h]{1,6}(?: uhr| am| pm)?)?,? (?:""" +
            """to (?:return|reply|respond|pay|send(?! back)|enrol{1,2}|submit)|""" +
            """pour (?:payer|repondre|renvoyer|retourner|envoyer|vous inscrire|regler)|""" +
            """per (?:pagare|rispondere|inviare|restituire|iscriverti)|zeit)(?![\p{L}])""",
    )

/** Worded the same whoever is to act, so the sentence has to ask the reader, or the phrase label. */
private val ASKED =
    overlappingWords(
        listOf("pay by", "pay before", "to be paid by", "must be paid by", "respond by", "reply by", "rsvp by") +
            listOf("submit by", "return by", "register by", "pagare entro") +
            listOf("bis spätestens", "spätestens bis", "spätestens am", "au plus tard le", "entro e non oltre") +
            listOf("no later than"),
    )

/** "Fällig jeweils zum 15., erstmals am": what is due over and over names its first day. */
private val FALLS_DUE = overlappingWords(listOf("due", "payable", "fällig", "zahlbar", "à payer", "da pagare"))
private val FIRST_ON =
    overlappingWords(
        listOf("erstmals am", "erstmals zum", "erstmalig am", "first on", "for the first time on") +
            listOf("pour la première fois le", "per la prima volta il"),
    )
private val OTHER_SENTENCE_PART = Regex("""[;:]""")

/** An office fixes the day for a paper of the reader's, not for anybody's application or offer. */
private val FIXED_ON =
    overlappingWords(
        listOf(
            """(?:délai|date limite) pour (?:déposer|retourner|renvoyer|envoyer|remettre|transmettre|rendre) """ +
                """(?:(?:votre|vos|ta|ton|tes) (?:déclaration|formulaire|dossier|attestation)s?|""" +
                """la déclaration|le formulaire|l'attestation)$A_FEW_WORDS est (?:fixée?|le)""",
            """(?:termine|scadenza) per (?:presentare|inviare|restituire|consegnare|compilare) """ +
                """(?:(?:la (?:tua|sua|vostra)|il (?:tuo|suo|vostro)) (?:dichiarazione|modulo|domanda)|""" +
                """la dichiarazione|il modulo)$A_FEW_WORDS è fissat[oa]""",
        ),
    )

private val ITALIAN = overlappingWords(listOf("scadenza", "data di scadenza", "scade il"))

/** French drops its article before a weekday: "avant vendredi". */
private const val BEFORE_A_DAY = "(?= (?:lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche))"

private val PREPOSITIONS =
    overlappingWords(
        listOf(
            "by",
            "before",
            "bis",
            "bis am",
            "bis zum",
            "avant le",
            "d'ici au",
            "d'ici le",
            "entro",
            "pour le",
            "non oltre il",
        ) +
            listOf("avant$BEFORE_A_DAY", "d'ici$BEFORE_A_DAY"),
    )

/** A limit only after an act of the reader's: "merci de la régler jusqu'au", not "patientez jusqu'au". */
private val UNTIL_AN_ACT = overlappingWords(listOf("jusqu'au", "jusqu'à", "fino al"))

private val AFTER =
    overlappingWords(listOf("is due", "is the deadline", "fällig", "zahlbar", "date limite"))

/** "due" is Italian for two, "alle due", and "due to" announces no date. */
private val ITALIAN_TWO = Regex("""(?<![\p{L}])(?:alle|le|i|tutte e|tra|fra|per|con|da|di|su|sono|solo|ogni) $""")
private val DUE_TO = Regex(""" to(?![\p{L}])""")
private val AMOUNT = wholeWords(listOf("amount due", "balance due"))

/** What before "by" or "bis" makes it a booking, an offer's end or a period. */
private val NO_DEADLINE =
    wholeWords(
        listOf(TO_ORDER, "book", "buy", "bestellen(?: sie)?", "commandez", "ordina", "gültig", "valid") +
            listOf("valable", "valido", "geöffnet", "open") +
            listOf("zeitraum", "period", "periode", "periodo"),
    )

/** The phrases on this line that a due date may follow. */
internal fun DateLine.dueCues(): List<Cue> {
    val due = places(DUE)
    val sums = due.filter { AMOUNT.matches(folded.substring(it)) }
    return due
        .filterNot(::meansTwo)
        .filterNot { folded.substring(it).endsWith("due") && DUE_TO.matchesAt(folded, it.last + 1) }
        // The "due" inside "amount due" announces a sum as much as the whole phrase does.
        .map { cue -> Cue(DateKind.Due, cue, amount = sums.any { it.last == cue.last }) } +
        places(WITH_COLON).filter { hasColonAfter(it) || isRightBeforeADate(it) }.map { Cue(DateKind.Due, it) } +
        places(LABELS).filter(::isLabel).map { Cue(DateKind.Due, it, labelNeed(it)) } +
        spanCues(DateKind.Due, DEADLINE_TO, IS, MOST_BETWEEN, OTHER_CLAUSE) +
        spanCues(DateKind.Due, FALLS_DUE, FIRST_ON, 1, OTHER_SENTENCE_PART) +
        spanCues(DateKind.Due, LAST_DAY_TO, ITS_COLON, MOST_TO_SEND, OTHER_PART) +
        cues(DateKind.Due, UNTIL, follows = UNTIL_WHAT) +
        cues(DateKind.Due, FIXED_ON) +
        cues(DateKind.Due, ENDS, Need.Bill) +
        cues(DateKind.Due, ASKED, Need.Ask) +
        cues(DateKind.Due, ITALIAN, Need.Bill) +
        places(UNTIL_AN_ACT)
            .filter { ACTS.containsMatchIn(folded.substring(sentence(it).first, it.first)) }
            .map { Cue(DateKind.Due, it, Need.Asking) } +
        places(PREPOSITIONS)
            .filterNot { NO_DEADLINE.containsMatchIn(wordBefore(it)) }
            .map { Cue(DateKind.Due, it, Need.Asking) }
}

/** The phrases on this line that a due date may stand before. */
internal fun DateLine.dueAfterCues(): List<Cue> = cues(DateKind.Due, AFTER)

/** "Échéance :" with its colon is a bill's unless it names a contract or a card. */
private fun DateLine.labelNeed(label: IntRange): Need = if (hasColonAfter(label)) Need.Term else Need.Bill

private fun DateLine.isRightBeforeADate(range: IntRange): Boolean = dates.any { it.range.first == range.last + 2 }

private fun DateLine.meansTwo(range: IntRange): Boolean =
    folded.substring(range) == "due" && ITALIAN_TWO.containsMatchIn(wordBefore(range))

private fun DateLine.wordBefore(range: IntRange): String = folded.wordsBefore(range.first, WORD_BEFORE)

/** "Votre déclaration d'impôt 2026". */
private const val A_FEW_WORDS = """(?: [^ .,;:!?]{1,20}){0,3}?"""

private const val WORD_BEFORE = 20
private const val MOST_BETWEEN = 4
private const val MOST_TO_SEND = 6
private val OTHER_CLAUSE = Regex("""[,;:]""")
