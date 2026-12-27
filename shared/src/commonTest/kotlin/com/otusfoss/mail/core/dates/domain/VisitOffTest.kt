package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VisitOffTest {
    private fun off(
        text: String,
        subject: String = "Hello",
    ) = withdrawals(subject, listOf(text), LocalDate(2027, 1, 12)).any { it.kind == DateKind.Event }

    @Test
    fun aCancelledVisitIsReadInTheFourLanguages() {
        listOf(
            "Ihr Termin am 12. März wurde abgesagt.",
            "Der Termin fällt aus.",
            "Le rendez-vous est annulé.",
            "L'appuntamento è annullato.",
            "We have to cancel your appointment.",
            "Sorry, we had to cancel your appointment on Friday.",
            "Your booking has been cancelled.",
        ).forEach { assertTrue(off(it), it) }
    }

    @Test
    fun aMovedVisitCountsWithAndWithoutItsNewDay() {
        assertTrue(off("Ihr Termin am 12. März wurde verschoben."))
        assertTrue(off("Your appointment was moved to 19 March."))
        assertTrue(off("Ihr Termin wurde auf den 19. März 2027 verschoben."))
        assertTrue(off("Your appointment has been rescheduled. We will be in touch."))
    }

    @Test
    fun theSubjectSaysItToo() {
        assertTrue(off("See you.", subject = "Booking cancelled"))
        assertTrue(off("See you.", subject = "Your appointment was moved"))
    }

    @Test
    fun aRuleOrAPartOfWhatWasBookedCallsNothingOff() {
        listOf(
            "You can cancel your appointment until the day before.",
            "If we have to cancel your appointment, we will call you.",
            "Termine müssen 24 Stunden vorher abgesagt werden.",
            "Your appointment has not been cancelled.",
            "One of your tickets was cancelled.",
            "Your return flight was cancelled.",
            "Your payment was moved.",
            "Your appointment is on 12 March.",
        ).forEach { assertFalse(off(it), it) }
    }

    @Test
    fun aCancelledOrderOrBillInTheSubjectTakesNoVisit() {
        assertFalse(off("See attached.", subject = "Order cancelled"))
        assertFalse(off("See attached.", subject = "Invoice cancelled"))
    }

    @Test
    fun aConditionAfterACommaLeavesTheVisit() {
        assertFalse(off("Your appointment is cancelled, if you do not pay the deposit."))
        assertTrue(off("Your appointment is cancelled, if you have questions please call us."))
    }
}
