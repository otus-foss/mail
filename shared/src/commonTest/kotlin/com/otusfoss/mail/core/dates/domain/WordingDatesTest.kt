package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"
private const val RENEWS = "Renewal 2027-01-29"

/** Common words for a bill, a renewal and a trial. */
class WordingDatesTest {
    @Test
    fun bills() =
        check(
            DateCase("a time between", "Payment is due by 11:59 PM on January 29.", DUE),
            DateCase("a weekday and time", "Please reply by 5pm on Friday 29 January.", DUE),
            DateCase("on or before", "Payment is due on or before 29 January.", DUE),
            DateCase("no later than", "Please transfer it no later than 29 January.", DUE),
            DateCase("fällig alone", "Fällig 29.01.2027", DUE),
            DateCase("procéder", "Merci de procéder au paiement avant le 29/01/2027.", DUE),
            DateCase("réglez", "Réglez la somme avant le 29/01/2027.", DUE),
            DateCase("zahle", "Bitte zahle bis 29.01.2027.", DUE),
            DateCase("paga", "Paga entro il 29/01/2027.", DUE),
            DateCase("remise", "Date limite de remise : 29 janvier 2027", DUE),
        )

    @Test
    fun otherWaysOfAsking() =
        check(
            DateCase("arrange", "Kindly arrange payment by 29 January.", DUE),
            DateCase("zahlbar with a term", "Zahlbar innert 30 Tagen, bis 29.01.2027.", DUE),
            DateCase("um Begleichung", "Wir bitten um Begleichung bis 29.01.2027.", DUE),
            DateCase("um Überweisung", "Wir bitten um Überweisung bis zum 29.01.2027.", DUE),
            DateCase(
                "faire parvenir",
                "Veuillez nous faire parvenir votre paiement au plus tard le 29/01/2027.",
                DUE,
            ),
        )

    @Test
    fun splitGermanVerbs() =
        check(
            DateCase("geben ab", "Bitte geben Sie die Unterlagen bis 29.01.2027 ab.", DUE),
            DateCase("reichen ein", "Bitte reichen Sie das Formular bis 29.01.2027 ein.", DUE),
            DateCase("senden zurück", "Bitte senden Sie den Vertrag bis 29.01.2027 zurück.", DUE),
        )

    @Test
    fun renewalsAndTrials() =
        check(
            DateCase("will be renewed", "Your plan will be renewed on 29 January.", RENEWS),
            DateCase("auto-renews", "Your plan auto-renews on 29 January.", RENEWS),
            DateCase("renew automatically", "Your subscription will renew automatically on 29 January 2027.", RENEWS),
            DateCase("unless cancelled", "Your plan renews automatically on 29 January unless cancelled.", RENEWS),
            DateCase("subscribing", "Thanks for subscribing. Next billing date: 29 January 2027", RENEWS),
            DateCase("for an amount", "Your plan renews for \$99.00 on 29 January.", RENEWS),
            DateCase("automatisch", "Dein Abo verlängert sich automatisch am 29.01.2027.", RENEWS),
            DateCase(
                "a trial of a product",
                "Your free trial of Boardly Pro ends on 29 January.",
                "TrialEnd 2027-01-29",
            ),
        )
}
