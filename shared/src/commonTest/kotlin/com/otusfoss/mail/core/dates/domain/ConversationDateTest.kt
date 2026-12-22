package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ConversationDateTest {
    private val folders =
        MailboxRole.entries.associate { it.wire to MessageFolder(it.wire, listOf(it.title), it) }

    private fun words(
        day: Int,
        kind: DateKind = DateKind.Due,
    ) = MailDate(kind, LocalDate(2027, 1, day), source = DateSource.Words("by then", 0, 2))

    private fun booked(
        day: Int,
        booking: String? = "AB12|1",
    ) = MailDate(DateKind.Event, LocalDate(2027, 1, day), booking = booking, source = DateSource.Booking)

    /** One mail of a conversation: the mailbox it is in and its dates. */
    private class Mail(
        val dates: List<MailDate>,
        val box: String = "inbox",
        val removed: Set<DateKind> = emptySet(),
    )

    private fun mail(vararg dates: MailDate) = Mail(dates.toList())

    /** The named date of [newestFirst] on 24 January: the mail's index and the date's day. */
    private fun named(vararg newestFirst: Mail): Pair<Int, Int>? {
        val byKey = newestFirst.withIndex().associate { MessageKey("ada", "${it.index}") to it.value }
        val found =
            conversationDate(
                byKey.map { it.key to setOf(it.value.box) },
                folders,
                LocalDate(2027, 1, 24),
                speaksFor = { spokenFor(byKey.getValue(it).dates, byKey.getValue(it).removed) },
            ) { byKey.getValue(it).dates }
        return found?.let { it.mail.emailId.toInt() to it.date.day.day }
    }

    @Test
    fun theNewestMailWithADateComingNamesIt() {
        assertEquals(1 to 30, named(mail(), mail(words(30)), mail(words(27))))
        assertNull(named(mail(), mail()))
        assertNull(named())
    }

    @Test
    fun aNewerMailsWordsSpeakForTheOlderDatesOfTheirKindAlsoWhenOver() {
        assertNull(named(mail(words(20)), mail(words(28))))
        assertNull(named(mail(words(20, DateKind.Event)), mail(booked(28))))
        assertEquals(1 to 28, named(mail(words(20)), mail(words(28, DateKind.Event))))
    }

    @Test
    fun aNewerBookingSpeaksForOlderDatesWithoutABookingOnly() {
        assertNull(named(mail(booked(20)), mail(words(28, DateKind.Event))))
        assertNull(named(mail(booked(20)), mail(booked(28, booking = null))))
        assertEquals(1 to 28, named(mail(booked(20)), mail(words(28))))
    }

    @Test
    fun aBoardingPassLeavesTheReturnFlightOfTheOlderConfirmation() {
        val boardingPass = mail(booked(23, "AB12|1"))
        val confirmation = mail(booked(23, "AB12|1"), booked(30, "AB12|2"))

        assertEquals(1 to 30, named(boardingPass, confirmation))
    }

    @Test
    fun bookingDataWithoutANumberSpeaksForNothing() {
        assertEquals(1 to 28, named(mail(booked(20, booking = null)), mail(words(28, DateKind.Event))))
    }

    @Test
    fun aMailWhoseDatesWereRemovedSpeaksForTheirKinds() {
        val removed = Mail(emptyList(), removed = setOf(DateKind.Due))

        assertNull(named(removed, mail(words(29)), mail(words(29))))
        assertEquals(2 to 29, named(removed, mail(words(27)), mail(words(29, DateKind.Event))))
    }

    @Test
    fun aMailInTrashOrSpamSpeaksForNothing() {
        listOf("trash", "junk", "sent", "drafts", "scheduled").forEach { box ->
            val quiet = Mail(listOf(words(30)), box)

            assertEquals(1 to 28, named(quiet, mail(words(28))), box)
        }
    }

    @Test
    fun withinOneMailTheSoonestDateComingStillCounts() {
        assertEquals(0 to 26, named(mail(words(20), words(26), words(30))))
    }
}
