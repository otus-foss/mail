package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlinx.serialization.Serializable

/**
 * A date that a mail's words take back from the older mail of its conversation: a visit that is off, a
 * bill that is paid, or a plan that ended. [day] is the one they name, and [month] a month they name
 * without one; both null when they name neither.
 * [moved] says that the visit goes ahead at another time, which the mail has. [except] is the new day,
 * for a mail that names only that. [billed] is the month of the bill the mail speaks of, when it names one.
 */
@Serializable
data class Withdrawal(
    val kind: DateKind,
    val day: LocalDate? = null,
    val moved: Boolean = false,
    val month: Int? = null,
    val except: LocalDate? = null,
    val billed: Int? = null,
) {
    /** A date the user moved is still the one its mail stated. */
    fun covers(date: MailDate): Boolean =
        date.kind == kind &&
            (day == null || day == date.namedDay) &&
            (except == null || except != date.namedDay) &&
            (month == null || month == date.namedDay.month.number) &&
            // Thanks for April's payment leave May's bill. A bill that names no month may be April's.
            (billed == null || date.billed == null || !isAnEarlierMonth(billed, date.billed))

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
    val title = subject.folded()
    val words = mail.foldedTexts + title
    val callsOff = words.any(::maySpeakOfAVisit)
    // Reading lines costs as much as finding their dates, so a mail without a word for any of this is not read.
    if (!callsOff && words.none(::maySpeakOfADeadline)) return emptyList()
    val body = mail.bodies.flatten()
    val lines = body + dateLines(subject)
    val sentences = lines.distinctSentences()
    val plans = listOf(DateKind.Renewal, DateKind.TrialEnd).takeIf { endsAPlan(sentences) }.orEmpty()
    val visits = if (callsOff) visitsOff(title, body.said(), arrived, endsAPlan = plans.isNotEmpty()) else emptyList()
    return visits +
        listOfNotNull(
            Withdrawal(DateKind.Due, billed = paidMonth(title, body.distinctSentences())).takeIf {
                takesBackADeadline(title, lines, sentences, paidOn = saysPaidOn(mail))
            },
        ) +
        plans.map { Withdrawal(it) }
}

private fun maySpeakOfADeadline(text: String): Boolean =
    speaksOfABill(text) || namesMoney(text) || mayTakeBackAPaper(text) || A_PLAN.containsMatchIn(text)

/**
 * Whether the mail says that a bill is cancelled, credited or paid, or that a paper is no longer due.
 * A mail that asks for money is a new bill, so there only news of this payment counts, and a part
 * payment leaves the rest due.
 */
private fun takesBackADeadline(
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
        // The body alone: a reply's subject still asks for the "missing documents".
        (!body.asksForMoney && saysThePaperIsSettled(body.sentences.map { it.words })) ||
        (!BILL_REPLACED.containsMatchIn(whole.page) && whole.sentences.any { saysTheBillIsGone(it.words, title) }) ||
        (
            sentences.none(UNSETTLED::containsMatchIn) &&
                !body.leavesARest &&
                body.sentences.none { saysOnlyOneThingIsFree(it.words) } &&
                (
                    paidOn || saysPaid(title, body, dueAhead = ASKS_TO_PAY.containsMatchIn(whole.page)) ||
                        (!body.asksForMoney && body.saysMoneyIsIn(title, namesMoney(whole.page)))
                )
        )
}

private fun Money.saysMoneyIsIn(
    title: String,
    namesMoney: Boolean,
): Boolean = sentences.any { saysTheMoneyIsIn(it.words, title, namesMoney) }

/** Whether a plan or a trial is over. A changed plan goes on. */
private fun endsAPlan(sentences: List<String>): Boolean =
    sentences.none { CHANGED.containsMatchIn(it) && !it.isSupposed() } &&
        (
            endsByItsState(sentences) ||
                sentences.any {
                    (A_PLAN.containsMatchIn(it) && (saysEnded(it) || saysPlanEnds(it))) || it.statesAny(HAS_ENDED)
                }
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

internal val ORDER_WORDS = Regex("""(?<![\p{L}])(?:order|\p{L}{0,20}bestellung|commande|ordine)(?![\p{L}])""")
