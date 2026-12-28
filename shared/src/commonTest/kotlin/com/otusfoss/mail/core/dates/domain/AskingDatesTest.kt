package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"

/** "by" and its kin are deadlines only when the sentence asks the reader to act by then. */
class AskingDatesTest {
    @Test
    fun payingVerbsThatAskNothing() =
        check(
            DateCase("no need", "You don't need to pay anything before 1 March 2027."),
            DateCase("do not", "Do not pay this before 1 March 2027."),
            DateCase("cancel", "Cancel before 31 January 2027 and you won't pay a thing."),
            DateCase("a condition", "If you cancel before 5 March 2027, you pay nothing."),
            DateCase("free until", "Kostenlose Stornierung bis 05.03.2027, danach zahlen Sie 80 %"),
            DateCase("French", "Si vous annulez avant le 5 mars 2027, vous n'aurez rien à payer."),
        )

    @Test
    fun theSendersPromise() =
        check(
            DateCase("wir melden", "Wir melden uns bis spätestens 29. Januar 2027 bei Ihnen."),
            DateCase("we reply", "We will reply by 29 January 2027."),
            DateCase("our team", "Our team will respond by 29 January 2027."),
            DateCase("nous", "Nous vous donnerons une réponse au plus tard le 29 janvier 2027."),
            DateCase("noi", "Ti faremo sapere entro e non oltre il 29 gennaio 2027."),
            DateCase("a delivery", "Ihre Bestellung trifft bis spätestens 29. Januar 2027 bei Ihnen ein."),
            DateCase("closed", "Bitte beachten Sie: bis spätestens 29. Januar ist die Praxis geschlossen."),
            DateCase("closed, first", "Bis spätestens 29. Januar ist die Praxis geschlossen."),
        )

    @Test
    fun theReaderIsAsked() =
        check(
            DateCase("please pay", "Please pay no later than 29 January 2027.", "Due 2027-01-29"),
            DateCase("do not forget", "Don't forget to pay by 29 January.", "Due 2027-01-29"),
            DateCase(
                "Sie",
                "Bitte melden Sie sich bis spätestens 29. Januar 2027 bei uns.",
                "Due 2027-01-29",
            ),
            DateCase("wir bitten", "Wir bitten Sie, bis spätestens 29.01.2027 zu zahlen.", "Due 2027-01-29"),
            DateCase("your payment", "Ihre Zahlung muss bis spätestens 29.01.2027 eingehen.", "Due 2027-01-29"),
            DateCase("a label", "Spätestens am: 29.01.2027", "Due 2027-01-29"),
            DateCase("a label alone", "Au plus tard le 29/01/2027", "Due 2027-01-29"),
            DateCase("answer", "Please reply by 29 January.", "Due 2027-01-29"),
        )

    @Test
    fun rightsAndOffers() =
        check(
            DateCase("you can return", "You can return your items by 29 January 2027."),
            DateCase("if you return", "If you return the shoes by 29 January, we pick them up."),
            DateCase("close", "You can close your account before 29 January 2027."),
            DateCase("object", "Widersprechen Sie bis 29.01.2027, sonst gilt die Änderung."),
            DateCase("order", "Bestellen Sie bis 29.01.2027 und bezahlen Sie später."),
            DateCase("a month, not a right", "Please submit the form by 5 May.", "Due 2027-05-05"),
        )

    @Test
    fun aContractsEndNeedsABill() =
        check(
            DateCase("insurance", "Date d'échéance : 31/12/2027", subject = "Votre contrat"),
            DateCase("in the subject", "Date d'échéance : 29/01/2027", "Due 2027-01-29", "Votre facture"),
            DateCase("beside it", "Montant dû, échéance : 29/01/2027 (facture 12)", "Due 2027-01-29"),
        )

    @Test
    fun whatTheDayIsGoodForIsNoPartOfTheRequest() =
        check(
            tuesday("child", "Please return the form by 29 January 2027 so that your child can take part.", DUE),
            tuesday("named", "Please return the form by 29 January 2027 so that Leo can join.", DUE),
            tuesday("invited", "Please join us by 29 January 2027."),
        )

    @Test
    fun aSemicolonAfterTheDayEndsWhatIsSaid() =
        check(tuesday("after", "The timetable will be ready by 29 January 2027; please keep this email."))

    @Test
    fun anOrderThatIsPlacedMayBePaidFor() =
        check(
            tuesday("your", "Please pay £80.00 for your order by 29 January 2027.", DUE),
            tuesday("numbered", "Please pay for order 1234 by 29 January 2027.", DUE),
            tuesday("transfer", "Please transfer £80.00 for your order by 29 January 2027.", DUE),
            tuesday("lure", "Please order by 29 January 2027."),
            tuesday("place", "Please place your order by 29 January 2027."),
        )
}
