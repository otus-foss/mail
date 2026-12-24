package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A phrase speaks of the date in its own clause, and of no document's date or start. */
class ClauseDatesTest {
    @Test
    fun aPhraseAfterItsDate() =
        check(
            DateCase("right after", "29.01.2027 Rechnung fällig", "Due 2027-01-29"),
            DateCase("words between", "On 3 February 2027 your plan renews.", "Renewal 2027-02-03"),
            DateCase("German order", "Am 3. Februar 2027 verlängert sich Ihr Abo.", "Renewal 2027-02-03"),
            DateCase("an opening comma", "On February 3, 2027, your plan renews.", "Renewal 2027-02-03"),
            DateCase("a French one", "Le 3 février 2027, votre abonnement se renouvelle.", "Renewal 2027-02-03"),
            DateCase("a later comma", "We wrote on 29.01.2027, the balance is payable later."),
            DateCase("across and", "Posted 29.01.2027 and the invoice is due."),
            DateCase("across a colon", "29.01.2027: your plan renews."),
            DateCase("too far", "29.01.2027 the amount for all your many ordered items is due."),
        )

    @Test
    fun aTermMakesThePhraseARule() =
        check(
            DateCase("within", "Rechnungsdatum 20.01.2027, zahlbar innert 30 Tagen"),
            DateCase("due within", "Invoice date 20 January 2027, payment is due within 14 days."),
            DateCase("an invoice number", "Invoice #1021 (January 20, 2027) is due in 30 days."),
            DateCase("upon receipt", "Your invoice was issued on January 20, 2027 and is due upon receipt."),
            DateCase("jours", "Facture émise le 20/01/2027, date limite de paiement : 30 jours."),
            DateCase("sous", "Le 29/01/2027, à payer sous 30 jours."),
            DateCase("entro", "Fattura del 29/01/2027, pagamento entro 30 giorni."),
            DateCase("sofort", "Am 29.01.2027 sofort fällig."),
            DateCase("à réception", "29/01/2027, payable à réception."),
            DateCase("before the phrase", "Am 29.01.2027 ist der Betrag innert 30 Tagen fällig."),
            DateCase("plain days", "Zahlbar 30 Tage nach dem 29.01.2027."),
        )

    @Test
    fun aDocumentsOwnDate() =
        check(
            DateCase("invoice date", "Invoice date: 29.01.2027 due"),
            DateCase("issued", "Issued 29 January 2027, payable by bank transfer."),
            DateCase("statement date", "Statement date 29.01.2027 is due"),
            DateCase("émise", "Émise le 29/01/2027 à payer"),
            DateCase("data fattura", "Data fattura: 29/01/2027 da pagare"),
            DateCase("in brackets", "Invoice #1021 (January 29, 2027) is due."),
            DateCase(
                "beside the real one",
                "Rechnungsdatum 20.01.2027, zahlbar bis 19.02.2027.",
                "Due 2027-02-19",
            ),
        )

    @Test
    fun startsAndLastDaysAreNoRenewal() =
        check(
            DateCase("from", "Your plan renews from 1 February 2027."),
            DateCase("starting", "Your subscription will be charged starting 1 February 2027."),
            DateCase("ab", "Ihr Abo verlängert sich ab dem 1. Februar 2027."),
            DateCase("à partir du", "Votre abonnement se renouvelle à partir du 1er février 2027."),
            DateCase("started", "Your trial started on 20 January 2027 and your plan renews monthly."),
            DateCase("signed up", "You signed up on 20 January 2027, your trial ends later."),
            DateCase("a term", "Your plan renews in 7 days."),
            DateCase("after months", "Ihr Abo verlängert sich nach 12 Monaten am 29.01.2027."),
            DateCase("negated", "Ihr Abo verlängert sich nicht automatisch am 29.01.2027."),
            DateCase("cancel by", "Cancel by 31 January 2027, otherwise your membership will renew."),
            DateCase(
                "the real day beside it",
                "Cancel by 31 January 2027, otherwise your membership will renew on 1 February 2027.",
                "Renewal 2027-02-01",
            ),
            DateCase("a trial that runs until", "Deine Testphase läuft bis 29.01.2027.", "TrialEnd 2027-01-29"),
        )
}
