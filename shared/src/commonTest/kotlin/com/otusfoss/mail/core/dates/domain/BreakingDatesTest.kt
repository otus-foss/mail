package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** Sentences real senders write that look like a date and mean something else. */
class BreakingDatesTest {
    @Test
    fun appointmentsThatDoNotHappen() =
        check(
            DateCase("dropped, in German", "Ihr Termin am 29.01.2027 um 14:00 Uhr entfällt leider."),
            DateCase("falls through", "Der Kurs fällt aus. Ihr Termin am 29.01.2027 findet nicht statt."),
            DateCase("will not take place", "Votre rendez-vous est prévu le 29/01/2027 mais n'aura pas lieu."),
            DateCase("struck off", "Il suo appuntamento del 29 gennaio è disdetto."),
            DateCase("never confirmed", "Your appointment on 29 January could not be confirmed."),
            DateCase("not yet confirmed", "Ihr Termin am 29.01.2027 ist noch nicht bestätigt."),
            DateCase("moved", "We have moved your appointment from 22 January to 29 January.", "Event 2027-01-29"),
            DateCase("table given up", "Your booking for 29 January at 19:30 has now been cancelled."),
        )

    @Test
    fun deadlinesThatMoved() =
        check(
            DateCase("extended", "The deadline of 29 January 2027 has been extended to 12 February 2027."),
            DateCase("extended, label first", "Deadline 29 January extended to 12 February."),
            DateCase("new day in German", "Die Zahlungsfrist vom 29.01.2027 wurde auf den 12.02.2027 verlängert."),
            DateCase("no longer due", "Your payment is no longer due on 29 January."),
            DateCase("not due", "Nothing is due on 29 January."),
            DateCase("no payment, in German", "Es ist keine Zahlung fällig am 29.01.2027."),
        )

    @Test
    fun datesThatAreNoDeadline() =
        check(
            DateCase("a parcel", "Your parcel is due on 29 January."),
            DateCase("closed", "Our office is closed until 29 January due to renovation."),
            DateCase("away", "I am out of the office until 29 January and will reply by then."),
            DateCase("a price", "These prices are valid until 29 January."),
            DateCase("money back", "Return the item by 29 January for a full refund."),
            DateCase("early payment", "Pay by 29 January and get 2% off your next order."),
            DateCase("not this year's day", "Payment due Thursday 29 January 2027."),
            DateCase("no such day", "Payment due 29 February 2027."),
            DateCase("a section", "Payment is due as described in section 3.2."),
            DateCase("an amount", "Amount due: 1.02"),
            DateCase("a statement's own date", "Statement date 29.01.2027, no payment is required."),
            DateCase("collected for you", "Sie müssen nichts überweisen, der Betrag ist nicht fällig am 29.01.2027."),
        )

    @Test
    fun whatStillCounts() =
        check(
            DateCase(
                "sent before, due later",
                "Die Rechnung vom 12.01.2027 haben Sie erhalten. Zahlbar bis 11.02.2027.",
                "Due 2027-02-11",
            ),
            DateCase(
                "how to cancel is no cancellation",
                "Your appointment on 29 January at 3 pm is confirmed. Cancel up to 24 hours before.",
                "Event 2027-01-29 15:00",
            ),
            DateCase(
                "a reminder that mentions paying",
                "If you have already paid, ignore this. Please pay by 29 January.",
                "Due 2027-01-29",
            ),
            DateCase(
                "a trial before its plan",
                "Your free trial ends on 29 January. Then your subscription renews monthly.",
                "TrialEnd 2027-01-29",
            ),
            DateCase(
                "an Italian trial",
                "La prova gratuita scade il 29 gennaio. Poi il pagamento è mensile.",
                "TrialEnd 2027-01-29",
            ),
            DateCase(
                "a French bill",
                "Merci de régler cette facture au plus tard le 29/01/2027.",
                "Due 2027-01-29",
            ),
        )
}
