package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"

/** Bills, forms and trials asked for or ended in plain words. */
class PlainBillsDatesTest {
    @Test
    fun aPoliteConditionAsks() =
        check(
            tuesday("german", "Wäre toll, wenn du mir den Beitrag bis am 29. Januar überweisen könntest.", DUE),
            tuesday("french", "Ce serait gentil si vous pouviez me virer la somme avant le 29 janvier.", DUE),
            tuesday("italian", "Sarebbe bello se potesse versare la quota entro il 29 gennaio.", DUE),
            tuesday("thought", "Wäre toll, wenn der Sommer bis am 29. Januar da wäre."),
        )

    @Test
    fun whatIsNeededBackPutFormallyOrCommandedAsks() =
        check(
            tuesday("back", "We need all of these back, filled in, by 29 January.", DUE),
            tuesday("ordinal", "Wir brauchen beide bis Freitag, 29. Januar unterschrieben zurück.", DUE),
            tuesday("deux", "Nous avons besoin des deux, signés, en retour avant le 29 janvier.", DUE),
            tuesday("ersuche", "Ich ersuche um Begleichung bis 29. Januar 2027.", DUE),
            tuesday("clitic", "Riconsegnalo entro il 29 gennaio 2027 in segreteria.", DUE),
            tuesday("you can", "Could you pay this by Friday 29 January, please? You can pay at the desk.", DUE),
            tuesday("answered", "Do I need to pay by Friday 29 January? No, the club covers it."),
        )

    @Test
    fun aLineThatEndsOnByGoesOn() =
        check(
            tuesday(
                "wrapped",
                "Fees are paid in advance, so please make sure this reaches us by\n" +
                    "Monday 1 February. Our details have not changed and are on the back of\nyour form.",
                "Due 2027-02-01",
            ),
        )

    @Test
    fun theLastDayOfATrialEndsIt() =
        check(
            tuesday("english", "The last day of your trial is Friday, 29 January.", "TrialEnd 2027-01-29"),
            tuesday("german", "Der letzte Tag deiner Testphase ist der 29. Januar.", "TrialEnd 2027-01-29"),
        )

    @Test
    fun ofTwoInstalmentsTheEarlierIsOwed() =
        check(
            mail(
                "Membership fee",
                "Instalment 1 (due 29/01/2027): 80.00 CHF\nInstalment 2 (due 30/04/2027): 80.00 CHF",
                DUE,
            ),
        )

    @Test
    fun aConfirmedBookingsGuestIsAwaited() =
        check(
            mail(
                "Your booking",
                "Your booking is confirmed. We look forward to welcoming you on Friday 29 January.\n" +
                    "Free cancellation until 25 January.",
                "Event 2027-01-29",
            ),
            mail("News", "We look forward to welcoming you on 29 January. Doors open on 25 January too."),
        )
}
