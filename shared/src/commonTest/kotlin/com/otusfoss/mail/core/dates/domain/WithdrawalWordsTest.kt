package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** What a newer mail's words take back from the older mail of its conversation. */
class WithdrawalWordsTest {
    /** Each withdrawal as its kind and day, such as "Event 03-12" or "Due". */
    private fun taken(
        text: String,
        subject: String = "Hello",
    ) = withdrawals(subject, listOf(text), LocalDate(2027, 1, 12)).joinToString {
        listOfNotNull(it.kind.name, it.day?.toString()?.drop("2027-".length)).joinToString(" ")
    }

    private fun check(
        expected: String,
        vararg texts: String,
    ) = texts.forEach { assertEquals(expected, taken(it), it) }

    @Test
    fun aVisitIsTakenBackOnTheDayItNames() =
        check(
            "Event 03-12",
            "Your appointment on 12 March 2027 was cancelled.",
            "Ihr Termin am 12. März 2027 wurde abgesagt.",
            "Votre rendez-vous du 12 mars a été annulé.",
            "Il tuo appuntamento del 12 marzo è stato annullato.",
            "Your flight on 12 March 2027 was cancelled.",
            "Your return flight on 12 March 2027 was cancelled.",
            "Der Termin am 12. März wurde verschoben, der am 19. März bleibt.",
            "Your appointment was moved from 12 March to 19 March.",
        )

    @Test
    fun twoNamedDaysGiveTwo() =
        check("Event 03-12, Event 03-19", "Your appointments on 12 March and 19 March were cancelled.")

    @Test
    fun withoutADayItCanMeanItTakesEveryDay() =
        check(
            "Event",
            "Your appointment has been cancelled.",
            "Your appointment was moved to 19 March.",
            "Ihr Termin wurde auf den 19. März 2027 verschoben.",
            "Your appointment was cancelled on 12 January.",
            "Your appointment on 05/03/2027 was cancelled.",
        )

    @Test
    fun aDeniedMoveTakesNothing() =
        check(
            "",
            "Your appointment has not been moved.",
            "Ihr Termin wurde nicht verschoben.",
            "Il tuo appuntamento non è stato spostato.",
            "Votre rendez-vous n'a pas été déplacé.",
            "Your appointment has not been cancelled.",
        )

    @Test
    fun aBillThatIsPaidOrOffLosesItsDueDate() {
        check(
            "Due",
            "We have received your payment for invoice 1021.",
            "Your invoice has been settled.",
            "Invoice 1021 has been cancelled.",
            "Wir haben Ihre Zahlung erhalten.",
            "Ihre Rechnung wurde beglichen.",
            "Damit ist die Rechnung beglichen.",
            "Votre facture est soldée.",
            "La fattura 1021 è stata annullata.",
        )
        assertEquals("Due", taken("Thank you.", subject = "Payment received"))
        assertEquals("Due", taken("Thank you.", subject = "Credit note CN-12"))
    }

    @Test
    fun newsOfAnotherOrAPartPaymentTakesNothing() =
        check(
            "",
            "Thank you for your payment last month. Please pay CHF 80 by 5 February.",
            "Thank you for your payment in advance.",
            "Your payment failed.",
            "We have received a part payment for invoice 1021.",
            "Wir haben eine Teilzahlung erhalten.",
            "Acompte reçu, merci pour votre paiement.",
            "Abbiamo ricevuto il suo ultimo pagamento. Importo da pagare: 20,00 €",
        )

    @Test
    fun anEndedPlanRenewsNoMore() =
        check(
            "Renewal, TrialEnd",
            "Your subscription has been cancelled.",
            "Your trial has ended.",
            "You've turned off auto-renew.",
            "Wir haben deine Kündigung erhalten.",
            "Vous avez résilié votre abonnement.",
            "Abbiamo ricevuto la tua disdetta.",
        )

    @Test
    fun howToCancelOrAChangedPlanEndsNothing() =
        check(
            "",
            "You can cancel your subscription at any time.",
            "You've upgraded your plan. Your old plan has been cancelled.",
            "Du hast gewechselt. Dein altes Abo ist gekündigt.",
        )

    @Test
    fun aReaderWhoCancelledAndASenderWhoCannotHostTakeTheVisit() =
        check(
            "Event",
            "You have cancelled your appointment.",
            "Vous avez annulé votre rendez-vous.",
            "Hai annullato la tua prenotazione.",
            "Sorry, we have to close that evening and can't host you.",
            "Your dentist has fallen ill, unfortunately. Please call us to arrange another day for your appointment.",
        )

    @Test
    fun aCancelledOrderTakesNoVisit() = check("", "Your order has been cancelled.", "Die Bestellung wurde storniert.")
}
