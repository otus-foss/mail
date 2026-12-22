package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/**
 * A date that a mail's words take back from the older mail of its conversation: a visit that is off, a
 * bill that is paid, or a plan that ended. [day] is the one they name, null when they name none.
 * [moved] says that the visit goes ahead at another time, which the mail has.
 */
@Serializable
data class Withdrawal(
    val kind: DateKind,
    val day: LocalDate? = null,
    val moved: Boolean = false,
) {
    /** A date the user moved is still the one its mail stated. */
    fun covers(date: MailDate): Boolean = date.kind == kind && (day == null || day == date.namedDay)

    /**
     * As [covers], for what the mail's own calendar file gives. After a move that is the new time, also
     * on the day the mail names, as when only the hour changed.
     */
    fun takesFromFile(date: MailDate): Boolean = covers(date) && !moved
}

/**
 * What [subject] and [texts], the sender's own words in a mail that [arrived] on that day, take back.
 * They say so by the same rules that keep a date out of the mail itself.
 */
internal fun withdrawals(
    subject: String,
    texts: List<String>,
    arrived: LocalDate,
): List<Withdrawal> = withdrawals(DateMail(subject, texts, arrived))

/** As above, for a mail whose lines are already read. */
internal fun withdrawals(mail: DateMail): List<Withdrawal> {
    val (subject, arrived) = mail.subject to mail.arrived
    val title = subject.partRead().folded()
    val words = mail.foldedTexts + title
    val callsOff = words.any(::mayCallOff)
    // Reading lines costs as much as finding their dates, so a mail without a word for any of this is not read.
    if (!callsOff && words.none { speaksOfABill(it) || A_PLAN.containsMatchIn(it) }) return emptyList()
    val body = mail.bodies.flatten()
    val lines = body + dateLines(subject)
    val sentences = lines.distinctSentences()
    val plans = listOf(DateKind.Renewal, DateKind.TrialEnd).takeIf { endsAPlan(sentences) }.orEmpty()
    val visits = if (callsOff) visitsOff(title, body.said(), arrived, endsAPlan = plans.isNotEmpty()) else emptyList()
    return visits +
        listOfNotNull(
            Withdrawal(DateKind.Due).takeIf {
                takesBackABill(title, lines, sentences, paidOn = saysPaidOn(mail))
            },
        ) +
        plans.map { Withdrawal(it) }
}

/**
 * The visits and bookings that do not happen as they stood: cancelled, moved or "fällt aus". Unlike
 * [saysCancelled] a move counts, since the old day is wrong either way. One part of several says
 * nothing, and one leg of a trip only when its day is named.
 */
private fun visitsOff(
    title: String,
    body: List<Said>,
    arrived: LocalDate,
    endsAPlan: Boolean,
): List<Withdrawal> {
    val heading = datedSentences(title)
    val all = body + heading
    // Each sentence is judged once. Only asking for another day looks at what stands before it.
    val once = all.distinctBy { it.words }
    // One part of several leaves the others standing.
    if (once.any { keepsAPart(it.words) }) return emptyList()
    val booked = once.any { namesAVisit(it.words) }
    // "Subscription cancelled" heads news of a plan, which is no visit.
    val cancelledAbove = heading.filter { saysInASubject(it.words) && (booked || !endsAPlan) }
    val said =
        once.filter {
            val words = asDone(it.words)
            saysCalledOff(words) && (namesAVisit(words) || (booked && saysItsStateIsOff(words)))
        } + cancelledAbove
    val taken = said.map { it.takenDays(arrived) }
    val days = taken.flatMap { it.days }.distinct()
    val moved = movesIt(said, all)
    return when {
        days.isNotEmpty() -> days.map { Withdrawal(DateKind.Event, it, moved) }
        taken.any { it.all } || asksForAnotherDay(all, body) -> listOf(Withdrawal(DateKind.Event, moved = moved))
        else -> emptyList()
    }
}

/** A sender who is ill names no visit, so only an order's mail is about something else. */
private fun asksForAnotherDay(
    all: List<Said>,
    body: List<Said>,
): Boolean = saysNeedsNewDay(body.map { it.words }) && all.none { ORDER_WORDS.containsMatchIn(it.words) }

/**
 * An order of goods is no visit. A sender who cannot host the reader, has to cancel without saying
 * what, or took it out of the diary names one without the word.
 */
private fun namesAVisit(sentence: String): Boolean =
    namesWhatIsBooked(ORDER_WORDS.replace(sentence, " ")) ||
        MEANS_A_VISIT.containsMatchIn(sentence) ||
        VISIT_WORDS.containsMatchIn(sentence) ||
        namesOurs(sentence)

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

/** "We have to cancel your appointment" reads as what anyone may do, and here it is done. */
private fun asDone(sentence: String): String = sentence.replace(WE_MUST_CANCEL, "we have cancelled your")

/**
 * Whether the mail says that a bill is cancelled, credited or paid. A mail that asks for money is a
 * new bill, so there only news of this payment counts, and a part payment leaves the rest due.
 */
private fun takesBackABill(
    title: String,
    lines: List<DateLine>,
    sentences: List<String>,
    paidOn: Boolean,
): Boolean {
    val whole = Money(lines)
    val above = lines.dropLastWhile { it.folded in title }
    // Most often nothing is dropped, and one reading of the page does for both.
    val body = if (above.size == lines.size) whole else Money(above)
    return saysBillOff(title, whole, lines) ||
        (
            sentences.none(UNSETTLED::containsMatchIn) &&
                !body.leavesARest &&
                (paidOn || saysPaid(title, body, dueAhead = ASKS_TO_PAY.containsMatchIn(whole.page)))
        )
}

/** Whether a plan or a trial is over. A changed plan goes on. */
private fun endsAPlan(sentences: List<String>): Boolean =
    sentences.none { CHANGED.containsMatchIn(it) && !it.isSupposed() } &&
        (
            endsByItsState(sentences) ||
                sentences.any {
                    (A_PLAN.containsMatchIn(it) && (saysEnded(it) || saysPlanEnds(it))) || it.statesAny(HAS_ENDED)
                }
        )

/** The words between a day and a new one or the one it was said on, at the end of what leads to it. */
internal val NEW_DAY =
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

internal val ASKS_TO_PAY =
    wholeWords(
        listOf("please pay", "pay by", "due date", "due on", "due by", "zahlbar", "zu zahlen", "bitte zahlen") +
            listOf("bitte bezahlen", "fällig", "à payer", "à régler", "échéance", "da pagare", "scadenza"),
    )

internal val A_PLAN =
    foldedRegex(
        """plan|subscri|membership|trial|renew|abo(?![uvlr])|mitglied|testphase|testzeit|vertrag|kündig|""" +
            """verlänger|resili|renouvel|essai|abbona|prova|disdett|rinnov""",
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

private val ORDER_WORDS = Regex("""(?<![\p{L}])(?:order|\p{L}{0,20}bestellung|commande|ordine)(?![\p{L}])""")
private val MEANS_A_VISIT =
    Regex(
        """(?<![\p{L}])(?:(?:host|seat|accommodate) you(?![\p{L}])|(?:have|had) to cancel[.!]?$|""" +
            """absagen[.!]?$|(?:out of|from) (?:the|our) diary(?![\p{L}]))""",
    )
private val WE_MUST_CANCEL = Regex("""(?<![\p{L}])we (?:have|had) to cancel your(?![\p{L}])""")
