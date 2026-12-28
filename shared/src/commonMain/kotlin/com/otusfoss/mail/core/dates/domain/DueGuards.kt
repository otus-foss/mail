package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords
import com.otusfoss.mail.core.text.wordsBefore

/**
 * Whether the due phrase at [cue] still leaves the reader a date to keep: something can be due, no
 * money comes in, and nothing grants, moves or turns it round.
 */
internal fun DateLine.stillDue(
    cue: Cue,
    date: WrittenDate,
    sentence: String,
    context: SourceContext,
): Boolean =
    namesSomethingDue(cue, sentence, context) &&
        !isNotTheReaders(cue, sentence, context) &&
        !isGranted(cue.range) &&
        !comesIn(date, sentence) &&
        !MOVED.containsMatchIn(sentence) &&
        !NEGATED.containsMatchIn(folded.wordsBefore(cue.range.first, REACH)) &&
        (PAYS.containsMatchIn(sentence) || !elsewise(sentence))

/**
 * A baby, a version and results are due too, so a bare "due" needs a word for a bill or a form
 * unless it labels. A "deadline" needs something to hand in or answer, and "return by" something
 * borrowed or to be filled in.
 */
private fun DateLine.namesSomethingDue(
    cue: Cue,
    sentence: String,
    context: SourceContext,
): Boolean =
    when {
        PETITION.containsMatchIn(sentence) -> {
            false
        }

        BORROWED_BY.containsMatchIn(sentence) -> {
            BORROWED.containsMatchIn("${context.subject} $sentence")
        }

        LENT_BACK.matchesAt(folded, cue.range.first) -> {
            context.words.lends
        }

        folded.substring(cue.range).startsWith("deadline") -> {
            !CANCELLING_BEFORE.containsMatchIn(folded.substring(0, cue.range.first)) &&
                ANSWERING.containsMatchIn("${context.subject} $folded ${context.near}") &&
                !isAnyonesDeadline(cue, context)
        }

        else -> {
            (folded.substring(cue.range).let { !BARE_DUE.matches(it) && !BARE_PAIRS.matches(it) }) ||
                labels(cue) ||
                OWED.containsMatchIn(sentence) ||
                followsAnAmount(cue) ||
                isABooksRow(cue, context)
        }
    }

/** "The Salt Path due 19 January", a row of a library's list. "is due" stays a sentence's. */
private fun DateLine.isABooksRow(
    cue: Cue,
    context: SourceContext,
): Boolean =
    context.words.lends && folded.substring(cue.range) == "due" && !folded.substring(0, cue.range.first).endsWith("is ")

/** Whether the phrase opens its line or its sentence, or a colon follows it. */
private fun DateLine.labels(cue: Cue): Boolean =
    isLabel(cue.range) || folded.substring(sentence(cue.range).first, cue.range.first).isBlank()

/** "The remaining CHF 40.00 is due" says what is due without a word for it. */
private fun DateLine.followsAnAmount(cue: Cue): Boolean =
    AMOUNT_BEFORE.containsMatchIn(folded.wordsBefore(cue.range.first, REACH))

private val AMOUNT_BEFORE =
    Regex("""(?:${MONEY.pattern})(?:[^.!?;]{0,30}?,)?(?: (?:is|remains|will be|are|est|sont|ist|sind))? $""")

/** Money that comes to the reader, or that is taken without them, is not theirs to pay. */
private fun DateLine.comesIn(
    date: WrittenDate,
    sentence: String,
): Boolean =
    MONEY_BACK.containsMatchIn(sentence) ||
        TO_THE_READER.containsMatchIn(sentence) ||
        INCOMING.containsMatchIn(sentence) ||
        BY_ITSELF.containsMatchIn(folded.substring(date.range.last + 1, sentence(date.range).last + 1))

/** A sentence that speaks of no payment may give a day for a delivery or for cancelling instead. */
private fun elsewise(sentence: String): Boolean =
    DELIVERY.containsMatchIn(sentence) || CANCELLING.containsMatchIn(sentence)

/**
 * Whether the "scadenza" or "échéance" at [label] speaks of a bill, since contracts, licences and
 * cards expire too: a word for a bill stands in its sentence, just before it, or on the line beside
 * it, or the subject names a bill.
 */
internal fun DateLine.namesABill(
    label: IntRange,
    context: SourceContext,
): Boolean {
    val sentence = sentenceText(label)
    val beside = folded.wordsBefore(label.first, REACH)
    return !EXPIRES.containsMatchIn(sentence) &&
        (
            BILL.containsMatchIn("$sentence $beside ${context.near}") || MONEY.containsMatchIn(context.near) ||
                BILL_SUBJECT.containsMatchIn(context.subject)
        )
}

/** "Assurance auto" beside an amount to pay names what the bill is for, not a policy that runs out. */
internal fun namesATerm(
    words: String,
    near: String,
): Boolean = EXPIRY.containsMatchIn(if (SUM_TO_PAY.containsMatchIn(near)) words.replace("assurance", " ") else words)

/**
 * Whether the mail is about a job to apply for, whose closing day is no deadline of the reader's:
 * two words that only such mail has, or one in the folded subject [title].
 */
internal fun isJobAdvert(
    title: String,
    lines: List<DateLine>,
): Boolean =
    (JOB.containsMatchIn(title) && !THE_READERS_APPLICATION.containsMatchIn(title)) ||
        lines
            .asSequence()
            .distinct()
            .flatMap { JOB.findAll(it.folded) }
            .map { it.value }
            .distinct()
            .take(2)
            .count() == 2

private val TO_THE_READER =
    foldedRegex(
        """(?<![\p{L}])(?:sie erhalten|du erhältst|wir überweisen (?:ihnen|dir)|you(?: will|'ll) (?:receive|get)|""" +
            """vous recevrez|tu recevras|riceverai|ricevera|riceverete)(?: \p{L}{1,12}){0,2} """ +
            """(?:zahlung|auszahlung|betrag|payment|payout|money|refund|paiement|versement|remboursement|""" +
            """pagamento|accredito|rimborso)(?![\p{L}])""",
    )

private const val REACH = 30

private val EXPIRY = wholeWords(listOf("contrat", "permis", "carte", "police", "assurance", "passeport", "garantie"))
private val SUM_TO_PAY = foldedRegex("""(?<![\p{L}])(?:à payer|à régler) ?:? ?(?:${MONEY.pattern})""")

/** These say nothing of what is due, so their sentence has to. */
private val BARE_DUE =
    wholeWords(
        listOf("due", "due on", "due by", "is due", "due on or before", "payable by", "payable on", "zahlbar am") +
            listOf("fällig", "fällig am", "fällig bis", "fällig per", "fällig zum", "exigible le", "pagabile entro") +
            listOf("payable avant le", "payable jusqu'au", "payable au plus tard le") +
            listOf("est du le", "est due le", "sera du le", "sont dus le"),
    )

private val LENT_BACK = foldedRegex("rückgabe")
private val BORROWED_BY = wholeWords(listOf("return by", "register by", "sign ?up", "signup"))
private val PETITION = wholeWords(listOf("petition", "pétition", "petizione"))
private val BORROWED =
    wholeWords(
        listOf("library", "loans?", "rental", "hired?", "borrowed", "books?", "keys?", "forms?", "class(?:es)?") +
            listOf("courses?", "camps?", "elections?"),
    )

private val ANSWERING =
    wholeWords(
        listOf("submit", "submission", "pay", "payment", "reply", "respond", "response", "register") +
            listOf("registration", "rsvp", "return", "send", "hand in", "apply", "application", "forms?") +
            listOf("fees?", "invoices?", "entry", "entries", "sign up", "enrol", "enroll", "enrolment", "enrollment"),
    )
private val CANCELLING_BEFORE = Regex("""(?<![\p{L}])(?:cancel|cancellation) $""")

private val INCOMING =
    Regex(
        wholeWords(
            listOf("dividends?", "pension", "salary", "wages", "payout", "benefit", "dividende[n]?", "rente") +
                listOf("lohn", "gehalt", "salaire", "stipendio", "dividendo", "pensione", "guthaben"),
        ).pattern + """|(?<![\p{L}])(?<!carte de )credit(?![\p{L}])(?![ -]card)""",
    )

/** After the date: the reader has nothing to do. */
private val BY_ITSELF = wholeWords(listOf("will be processed", "will be taken", "will be collected"))

/** Money that comes to the reader is not theirs to pay. */
private val MONEY_BACK =
    wholeWords(
        listOf("refund", "refunded", "reimburse", "reimbursement", "we will pay", "we'll pay") +
            listOf("we will transfer", "we'll transfer", "we will send", "we will return", "we'll send") +
            listOf("we pay", "wir zahlen", "\\p{L}{0,12}auszahlung") +
            listOf("\\p{L}{0,12}erstattung", "erstatten", "gutschrift", "wir überweisen", "wir werden überweisen") +
            listOf("remboursement", "rembourserons", "rimborso", "rimborseremo"),
    )

/** The date beside an extended deadline is as often the old one as the new one. */
private val MOVED =
    wholeWords(
        listOf("extended", "extension", "postponed", "moved to", "verlängert", "verschoben", "prolongée?") +
            listOf("prorogée?", "reportée?", "repoussée?", "prorogat[oa]", "rinviat[oa]", "posticipat[oa]"),
    )

/** Right before a phrase these turn it round: "no longer due", "nicht fällig", "nothing is due". */
private val NEGATED =
    Regex(
        """(?<![\p{L}])(?:not|no longer|nothing(?: is)?|no (?:payment|amount)(?: is)?""" +
            """|nicht(?: mehr)?|nichts(?: ist)?|keine? (?:zahlung|betrag)(?: ist)?""" +
            """|pas|plus|non(?: e(?: piu)?)?|nulla e) $""",
    )

/** Words that show a sentence is about money to pay. */
private val PAYS =
    wholeWords(
        listOf("pay", "pays", "payment", "payable", "paid", "invoice", "bill", "amount", "balance") +
            listOf("\\p{L}{0,12}zahlen", "\\p{L}{0,20}zahlung(?:s\\p{L}{0,12})?", "zahlbar", "\\p{L}{0,20}rechnung") +
            listOf("betrag", "überweisen", "begleichen", "payer", "paiement", "facture", "montant", "régler") +
            listOf("pagare", "pagamento", "pagabile", "fattura", "bolletta", "importo", "rata"),
    )

private val DELIVERY =
    wholeWords(
        listOf("delivery", "delivered", "deliver", "parcel", "package", "shipment", "shipping", "arrive") +
            listOf("arrives", "arrival", "lieferung", "geliefert", "liefern", "zustellung", "zugestellt", "paket") +
            // "Va consegnato" and "deve essere consegnato" say what the reader hands in.
            listOf("sendung", "livraison", "livré", "livrée", "colis", CONSEGNA, "(?<!va |essere )consegnato") +
            listOf("pacco") +
            listOf("spedizione"),
    )

private val BILL =
    wholeWords(
        listOf("fattura", "bolletta", "pagamento", "rata", "importo") +
            listOf("factures?", "paiement", "montant", "à payer", "cotisation", "loyer"),
    )

/** A subject about a payment names no bill: "Your card payment" may be about a card that expires. */
internal val BILL_SUBJECT =
    wholeWords(
        listOf("fattur[ae]", "bollett[ae]", "rat[ae]", "factures?", "invoices?", "bills?", "\\p{L}{0,20}rechnung"),
    )

private val EXPIRES = wholeWords(listOf("contratto", "patente", "carta", "polizza", "documento", "passaporto"))

/** "Votre dossier de candidature" is the reader's own application, with papers to send. */
private val THE_READERS_APPLICATION =
    foldedRegex(
        """(?<![\p{L}])(?:your application|(?:votre|ton) (?:dossier de )?candidature|""" +
            """(?:ihre|deine) bewerbung|(?:la sua|la tua) candidatura)(?![\p{L}])""",
    )

/** Words that only mail about a job has. */
private val JOB =
    wholeWords(
        listOf("vacancy", "vacancies", "applicants?", "job (?:opening|advert|offer|posting)", "position to fill") +
            listOf("cv", "bewerbung(?:en)?", "bewerben", "stellenangebot", "stelleninserat", "offene stelle") +
            listOf("stellenausschreibung", "candidatures?", "offre d'emploi", "poste à pourvoir") +
            listOf("candidatur[ae]", "curriculum", "offerta di lavoro"),
    )
