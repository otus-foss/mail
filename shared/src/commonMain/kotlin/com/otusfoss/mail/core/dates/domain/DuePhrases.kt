package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.overlappingWords
import com.otusfoss.mail.core.text.wholeWords

private val DUE =
    overlappingWords(
        listOf("due", "due on", "due by", "due date", "is due", "payment due", "amount due", "balance due") +
            listOf("payable by", "payable on", "pay by", "pay before", "to be paid by", "must be paid by") +
            listOf("deadline", "submission deadline", "respond by", "reply by", "rsvp by", "submit by") +
            listOf("return by", "register by") +
            listOf("zahlbar bis", "zahlbar am", "zu zahlen bis", "zu bezahlen bis", "zu begleichen bis") +
            listOf("zu überweisen bis", "fällig am", "fällig bis", "fällig per", "fällig zum", "fälligkeit") +
            listOf("fälligkeitsdatum", "zahlungsfrist", "zahlungsziel", "zahlungstermin", "zahlung bis") +
            listOf("bis spätestens", "spätestens bis", "spätestens am", "frist", "abgabefrist", "abgabetermin") +
            listOf("einsendeschluss", "anmeldeschluss", "einreichfrist", "rückmeldung bis", "antwort bis") +
            listOf("à payer avant le", "à payer au plus tard le", "à payer jusqu'au", "à régler avant le") +
            listOf("à régler au plus tard le", "à régler jusqu'au", "payable avant le", "payable jusqu'au") +
            listOf("payable au plus tard le", "exigible le", "au plus tard le", "date d'échéance", "date limite") +
            listOf("date limite de paiement", "date limite de réponse", "date limite d'inscription") +
            listOf("délai de paiement") +
            listOf("da pagare entro", "pagabile entro", "pagare entro", "pagamento entro", "termine di pagamento") +
            listOf("termine ultimo", "entro e non oltre"),
    )

/** "fällig" alone needs its colon. */
private val WITH_COLON = overlappingWords(listOf("fällig"))
private val LABELS = overlappingWords(listOf("échéance"))
private val ITALIAN = overlappingWords(listOf("scadenza", "data di scadenza", "scade il"))
private val PREPOSITIONS = overlappingWords(listOf("by", "before", "bis", "avant le", "au plus tard le", "entro"))
private val AFTER =
    overlappingWords(listOf("is due", "is the deadline", "fällig", "zahlbar", "date limite"))

/** "due" is Italian for two, "alle due", and "due to" announces no date. */
private val ITALIAN_TWO = Regex("""(?<![\p{L}])(?:alle|le|i|tutte e|tra|fra|per|con|da|di|su|sono|solo|ogni) $""")
private val DUE_TO = Regex(""" to(?![\p{L}])""")
private val AMOUNT = wholeWords(listOf("amount due", "balance due"))

/** What before "by" or "bis" makes it a booking, an offer's end or a period. */
private val NO_DEADLINE =
    wholeWords(
        listOf("order", "book", "buy", "gültig", "valid", "valable", "valido", "geöffnet", "open") +
            listOf("zeitraum", "period", "periode", "periodo"),
    )

/** The phrases on this line that a due date may follow. */
internal fun DateLine.dueCues(): List<Cue> =
    places(DUE)
        .filterNot(::meansTwo)
        .filterNot { folded.substring(it).endsWith("due") && DUE_TO.matchesAt(folded, it.last + 1) }
        .map { Cue(DateKind.Due, it, amount = AMOUNT.matches(folded.substring(it))) } +
        places(WITH_COLON).filter(::hasColonAfter).map { Cue(DateKind.Due, it) } +
        places(LABELS).filter(::isLabel).map { Cue(DateKind.Due, it) } +
        cues(DateKind.Due, ITALIAN, Need.Bill) +
        places(PREPOSITIONS)
            .filterNot { NO_DEADLINE.containsMatchIn(wordBefore(it)) }
            .map { Cue(DateKind.Due, it, Need.PayingVerb) }

/** The phrases on this line that a due date may stand before. */
internal fun DateLine.dueAfterCues(): List<Cue> = cues(DateKind.Due, AFTER)

private fun DateLine.meansTwo(range: IntRange): Boolean =
    folded.substring(range) == "due" && ITALIAN_TWO.containsMatchIn(wordBefore(range))

private fun DateLine.wordBefore(range: IntRange): String =
    folded.substring(maxOf(0, range.first - WORD_BEFORE), range.first)

private const val WORD_BEFORE = 10
