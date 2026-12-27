package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** A later mail that gives the visit another day takes back every day but that one. */
class AnotherDayTest {
    @Test
    fun theNewDayReplacesAnyOther() =
        listOf(
            "As discussed, we'll see you on Thursday 4 February at 9.30am.",
            "That works for me. So it's Thursday 4 February at 11.",
            "Wie am Telefon besprochen sehen wir uns am Donnerstag, 4. Februar um 9.30 Uhr.",
            "Nous vous recevrons finalement le jeudi 4 février à 9h30.",
        ).forEach { assertEquals(listOf(LocalDate(2027, 2, 4)), replacedBy(it), it) }

    @Test
    fun aVisitOnTheNewDayStays() {
        val back = Withdrawal(DateKind.Event, moved = true, except = LocalDate(2027, 2, 4))

        assertEquals(
            listOf(false, true),
            listOf(LocalDate(2027, 2, 4), LocalDate(2027, 1, 28)).map {
                back.covers(MailDate(DateKind.Event, it, source = DateSource.Booking))
            },
        )
    }

    @Test
    fun aSecondVisitADeadlineAndAnOfferReplaceNothing() =
        listOf(
            "Your next appointment is now booked too: 4 February at 9.30am.",
            "As agreed, please send us the form by 4 February at noon.",
            "You can now see us on 4 February at 9.30am, too.",
            "Could we now meet on 4 February at 10?",
        ).forEach { assertEquals(emptyList(), replacedBy(it), it) }

    @Test
    fun aDayOnlyOfferedReplacesNothing() =
        listOf(
            "We could see you on 4 February at 10:00 instead.",
            "We might now meet on 4 February at 10:00.",
        ).forEach { assertEquals(emptyList(), replacedBy(it), it) }

    @Test
    fun aClockAloneNeedsAVisitOrAMove() {
        val notice = "Your invoice is now available online as of 4 February at 10:00."

        assertEquals(emptyList(), replacedBy(notice))
        assertEquals(
            listOf(LocalDate(2027, 2, 4)),
            replacedBy("We've moved your appointment. It's now 4 February at 10."),
        )
        assertEquals(listOf(LocalDate(2027, 2, 4)), replacedBy("We can't make it. See you 4 February instead."))
    }

    private fun replacedBy(text: String): List<LocalDate> =
        withdrawals("Hello", listOf(text), LocalDate(2027, 1, 12)).mapNotNull { it.except }
}
