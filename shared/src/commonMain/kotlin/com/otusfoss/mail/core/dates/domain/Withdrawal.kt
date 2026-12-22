package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.wholeWords
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/**
 * A date that a mail's words take back from the older mail of its conversation: a visit that is off, a
 * bill that is paid, or a plan that ended. [day] is the one they name, null when they name none.
 */
@Serializable
data class Withdrawal(
    val kind: DateKind,
    val day: LocalDate? = null,
) {
    /** A date the user moved is still the one its mail stated. */
    fun covers(date: MailDate): Boolean = date.kind == kind && (day == null || day == date.namedDay)
}

/**
 * What [subject] and [texts], the sender's own words in a mail that [arrived] on that day, take back.
 * They say so by the same rules that keep a date out of the mail itself.
 */
internal fun withdrawals(
    subject: String,
    texts: List<String>,
    arrived: LocalDate,
): List<Withdrawal> {
    val title = subject.partRead().folded()
    val lines = (texts + subject).map(::dateLines)
    val sentences = lines.flatten().flatMap { it.sentences() }
    val plans = listOf(DateKind.Renewal, DateKind.TrialEnd).takeIf { endsAPlan(sentences) }.orEmpty()
    return visitsOff(title, texts, arrived) +
        listOfNotNull(Withdrawal(DateKind.Due).takeIf { takesBackABill(title, lines.flatten(), sentences) }) +
        plans.map { Withdrawal(it) }
}

/**
 * The visits and bookings that do not happen as they stood: cancelled, moved or "fällt aus". Unlike
 * [saysCancelled] a move counts, since the old day is wrong either way. One part of several says
 * nothing, and one leg of a trip only when its day is named.
 */
private fun visitsOff(
    title: String,
    texts: List<String>,
    arrived: LocalDate,
): List<Withdrawal> {
    if (saysNothingOff(title, texts)) return emptyList()
    val body = texts.flatMap(::datedSentences)
    val heading = datedSentences(title)
    // One part of several leaves the others standing.
    val partOnly = (body + heading).any { keepsAPart(it.words) }
    val said =
        (body + heading).filter { saysCalledOff(asDone(it.words)) && namesWhatIsBooked(asDone(it.words)) } +
            heading.filter { saysInASubject(it.words) }
    val taken = said.takeUnless { partOnly }.orEmpty().map { it.takenDays(arrived) }
    val days = taken.flatMap { it.days }.distinct()
    return when {
        days.isNotEmpty() -> days.map { Withdrawal(DateKind.Event, it) }
        taken.any { it.all } -> listOf(Withdrawal(DateKind.Event))
        else -> emptyList()
    }
}

/** What one sentence takes: the [days] it names, or [all] when it names none it could mean. */
private class Taken(
    val days: List<LocalDate>,
    val all: Boolean,
)

/**
 * A day that the sentence says stays, moves to, or was cancelled on is not the one taken back. A day
 * in doubt, such as 05/03 in an English mail, counts as none when the sentence names no other.
 */
private fun Said.takenDays(arrived: LocalDate): Taken {
    val (stays, others) = days.partition { STAYS.containsMatchIn(it.clause) }
    val off = others.filterNot { NEW_DAY.containsMatchIn(it.lead) || SAID_ON.containsMatchIn(it.lead) }
    val named = off.mapNotNull { possibleDays(it.date, arrived, DateKind.Event)?.singleOrNull() }
    val oneLeg = ONE_WAY.containsMatchIn(words)
    return Taken(named, all = named.isEmpty() && stays.isEmpty() && !oneLeg)
}

/**
 * [sentence] as [saysCalledOff] can read it. It takes the "to cancel" of "we have to cancel your
 * appointment" for what anyone may do, and the dot of "auf den 19. März verschoben" for an end.
 */
private fun asDone(sentence: String): String =
    sentence.replace(WE_MUST_CANCEL, "we have cancelled your").replace(ORDINAL_DOT, "$1 ")

/**
 * Whether the mail says that a bill is cancelled, credited or paid. A mail that asks for money is a
 * new bill, so there only news of this payment counts, and a part payment leaves the rest due.
 */
private fun takesBackABill(
    title: String,
    lines: List<DateLine>,
    sentences: List<String>,
): Boolean {
    val folded = lines.map { it.folded }
    val page = folded.joinToString(" ")
    return saysBillOff(title, sentences, folded) ||
        (
            sentences.none(UNSETTLED::containsMatchIn) &&
                saysPaid(title, sentences, page, dueAhead = ASKS_TO_PAY.containsMatchIn(page))
        )
}

/** Whether a plan or a trial is over. A changed plan goes on. */
private fun endsAPlan(sentences: List<String>): Boolean =
    sentences.none { CHANGED.containsMatchIn(it) && !isHypothetical(it) } &&
        sentences.any {
            (A_PLAN.containsMatchIn(it) && (saysEnded(it) || saysPlanEnds(it))) ||
                (HAS_ENDED.containsMatchIn(it) && !isHouseRule(it))
        }

/** The words between a day and a new one or the one it was said on, at the end of what leads to it. */
private val NEW_DAY =
    Regex(
        """(?<![\p{L}])(?:to|auf|au|al|all'|instead|stattdessen|new date|new time|neuer termin|neu|""" +
            """nouvelle date|nuova data)(?: the| den| dem| le| il)?(?: [\p{L}]{1,10},)? ?:? ?$""",
    )
private val SAID_ON =
    Regex(
        """(?<![\p{L}])(?:cancell?ed|received|storniert|abgesagt|annulee?|annullat[oa]|""" +
            """erhalten|recue?|ricevut[oa])(?: on| am| le| il| as of)(?: the)? $""",
    )
private val STAYS =
    Regex(
        """(?<![\p{L}])(?:stays?|remains?|unchanged|still on|goes ahead|bleibt|findet statt|besteht|""" +
            """reste|maintenue?|resta|rimane)(?![\p{L}])""",
    )

private val UNSETTLED =
    wholeWords(
        listOf("failed", "declined", "unsuccessful", "not successful", "part payment", "partial payment") +
            listOf("instal?lment", "deposit", "in advance", "fehlgeschlagen", "abgelehnt", "teilzahlung") +
            listOf("teilbetrag", "anzahlung", "ratenzahlung", "im voraus", "échoué", "refusé", "acompte") +
            listOf("paiement partiel", "d'avance", "par avance", "rifiutato", "non riuscito", "acconto") +
            listOf("pagamento parziale", "in anticipo", "anticipatamente"),
    )

private val ASKS_TO_PAY =
    wholeWords(
        listOf("please pay", "pay by", "due date", "due on", "due by", "zahlbar", "zu zahlen", "bitte zahlen") +
            listOf("bitte bezahlen", "fällig", "à payer", "à régler", "échéance", "da pagare", "scadenza"),
    )

private val A_PLAN =
    Regex(
        """plan|subscri|membership|trial|renew|abo|mitglied|testphase|testzeit|vertrag|kundig|kuendig|""" +
            """verlanger|resili|renouvel|essai|abbona|prova|disdett|rinnov""",
    )

private val HAS_ENDED =
    Regex(
        """(?<![\p{L}])(?:plan|subscription|membership|trial|abo|abonnement|mitgliedschaft|testphase|""" +
            """essai|abbonamento|prova gratuita)(?: [^ ]{1,20}){0,2} (?:has ended|has expired|is over|""" +
            """ist abgelaufen|ist beendet|a pris fin|est termine|e terminat[oa]|e scadut[oa])(?![\p{L}])""",
    )

private val CHANGED =
    wholeWords(
        listOf("upgraded", "downgraded", "switched to", "changed your (?:plan|subscription)", "plan has changed") +
            listOf("gewechselt", "umgestellt", "êtes passée? à", "a été modifiée?", "sei passat[oa]"),
    )

private val WE_MUST_CANCEL = Regex("""(?<![\p{L}])we (?:have|had) to cancel your(?![\p{L}])""")
private val ORDINAL_DOT = Regex("""(?<!\d)(\d{1,2})\. """)
