package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"
private const val RENEWS = "Renewal 2027-01-29"
private const val VISITED = "Event 2027-01-29"

/** Each word of a rule's list on its own, beside a sentence that does give the date. */
class ListedWordsDatesTest {
    @Test
    fun anAndOrOrEndsTheClause() =
        check(
            DateCase("control", "29 January is due for rent.", DUE),
            DateCase("and", "29 January and is due for rent."),
            DateCase("or", "29 January or is due for rent."),
            DateCase("control German", "29.01.2027 Miete fällig", DUE),
            DateCase("und", "29.01.2027 und Miete fällig"),
            DateCase("control French", "29/01/2027 date limite", DUE),
            DateCase("et", "29/01/2027 et date limite"),
            DateCase("e", "29.01.2027 e is due for rent."),
        )

    @Test
    fun aTermAfterThePhraseGivesNothing() =
        check(
            DateCase("innerhalb", "Zahlbar innerhalb 30 Tagen nach dem 29.01.2027."),
            DateCase("binnen", "Fällig binnen 10 Tagen: 29.01.2027"),
            DateCase("fällig alone", "fällig 01.02.2027", "Due 2027-02-01"),
        )

    @Test
    fun aDocumentsOwnDate() =
        check(
            DateCase("dated", "Invoice dated 29 January is due."),
            DateCase("bill date", "Bill date 29/01/2027 is due."),
            DateCase("Ausstellungsdatum", "Ausstellungsdatum 29.01.2027 fällig"),
            DateCase("date de facture", "Date de facture 29/01/2027 date limite"),
            DateCase("control Italian", "Fattura. Scadenza: 29/01/2027", DUE),
            DateCase("emessa il", "Fattura. Scadenza: emessa il 29/01/2027"),
        )

    @Test
    fun aStartOrALastDayIsNoRenewal() =
        check(
            DateCase("control", "On 29 January your plan renews.", RENEWS),
            DateCase("until", "Until 29 January your plan renews monthly."),
            DateCase("by", "By 29 January your plan renews."),
            DateCase("before", "Before 29 January your plan renews monthly."),
            DateCase("from", "From 29 January your plan renews monthly."),
            DateCase("starting", "Starting 29 January your plan renews monthly."),
            DateCase("since", "Since 29 January your plan renews monthly."),
            DateCase("as of", "As of 29 January your plan renews monthly."),
            DateCase("begins", "Your plan begins 29 January, renews monthly."),
            DateCase("signed up", "You signed up 29 January. Your plan renews monthly."),
            DateCase("control German", "Am 29.01.2027 verlängert sich dein Abo.", RENEWS),
            DateCase("ab", "Ab 29.01.2027 verlängert sich dein Abo monatlich."),
            DateCase("spätestens", "Spätestens 29.01.2027 verlängert sich dein Abo."),
            DateCase("seit", "Seit 29.01.2027 verlängert sich dein Abo monatlich."),
            DateCase("control French", "Le 29/01/2027 votre abonnement se renouvelle.", RENEWS),
            DateCase("à partir du", "À partir du 29/01/2027 votre abonnement se renouvelle."),
            DateCase("depuis", "Depuis le 29/01/2027 votre abonnement se renouvelle."),
            DateCase("control Italian", "Il 29/01/2027 l'abbonamento si rinnova.", RENEWS),
            DateCase("dal", "Dal 29/01/2027 l'abbonamento si rinnova."),
            DateCase("a partire dal", "A partire dal 29/01/2027 l'abbonamento si rinnova."),
        )

    @Test
    fun aLastDayOrAPriceIsNoVisit() =
        check(
            DateCase("control", "Your appointment is on 29 January.", VISITED),
            DateCase("until", "Your appointment can be picked until 29 January."),
            DateCase("avant", "Votre rendez-vous est à confirmer avant le 29/01/2027."),
            DateCase("entro", "Il suo appuntamento va confermato entro il 29/01/2027."),
            DateCase("received", "Your appointment request was received 29 January."),
            DateCase("free of charge", "Your appointment is free of charge on 29 January."),
            DateCase("kostenlos", "Ihr Termin ist kostenlos am 29.01.2027."),
            DateCase("gratuit", "Votre rendez-vous gratuit le 29/01/2027."),
            DateCase("thank you for", "Thank you for your appointment on 29 January.", VISITED),
            DateCase("modifier", "Pour modifier votre rendez-vous du 29/01/2027, appelez-nous."),
        )

    @Test
    fun aRuleForEveryVisitCallsNothingOff() =
        check(
            visitAnd("hours", "An appointment that was cancelled hours before is charged."),
            visitAnd("vorher", "Wird ein Termin nicht vorher abgesagt, verrechnen wir ihn."),
            visitAnd("im Voraus", "Ein Termin wird nur im Voraus storniert."),
            visitAnd("after", "After an appointment has been moved you get a message."),
            visitAnd("less than", "A visit that was cancelled less than a day ahead is charged."),
            visitAnd("si la", "Si la séance est annulée, des frais sont facturés."),
        )

    @Test
    fun aReportOfACancellationCallsTheVisitOff() =
        check(
            visitAnd("received", "We have received your cancellation.", expected = ""),
            visitAnd("Absage", "Wir haben Ihre Absage erhalten.", expected = ""),
            visitAnd("annulation", "Nous avons bien reçu votre annulation.", expected = ""),
            visitAnd("disdetta", "Abbiamo ricevuto la tua disdetta.", expected = ""),
        )

    @Test
    fun aDayThatCouldBeTwoStaysOpen() =
        check(
            DateCase("German", "Zahlbar bis 05.02.2027.", "Due 2027-02-05"),
            DateCase("French", "Merci de payer avant le 05/02/2027."),
            DateCase("Italian", "Ti preghiamo di pagare entro il 05/02/2027."),
        )

    @Test
    fun thanksDoNotHideALaterHourOrYear() =
        check(
            DateCase(
                "this evening",
                "Thank you, your table is booked for 20 January at 19:30.",
                "Event 2027-01-20 19:30",
            ),
            DateCase(
                "a year ahead",
                "Thank you, your appointment is on 20 January 2028 at 09:00.",
                "Event 2028-01-20 09:00",
            ),
            DateCase("the booking itself", "Thank you for your booking on 20 January at 09:15."),
        )
}

private fun visitAnd(
    rule: String,
    sentence: String,
    expected: String = VISITED,
): DateCase = DateCase(rule, "Your appointment is on 29 January. $sentence", expected)
