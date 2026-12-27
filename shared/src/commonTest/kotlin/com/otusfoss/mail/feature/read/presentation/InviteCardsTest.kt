package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.calendars.domain.CalendarChoice
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.feature.read.domain.EventTime
import com.otusfoss.mail.feature.read.domain.Invite
import com.otusfoss.mail.feature.read.domain.InviteAnswer
import com.otusfoss.mail.feature.read.domain.InviteFile
import com.otusfoss.mail.feature.read.domain.InviteKind
import com.otusfoss.mail.feature.read.domain.Invites
import com.otusfoss.mail.feature.read.presentation.components.dayView
import com.otusfoss.mail.testing.mailMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class InviteCardsTest {
    private val source = InviteFile(mailMessage("m1"), MailAttachment("invite.ics", "text/calendar", 900, "ics"))
    private val work = CalendarChoice("work", "Work", color = null)
    private val home = CalendarChoice("home", "Home", color = null)
    private val time = EventTime(LocalDateTime(2026, 10, 14, 14, 0), LocalDateTime(2026, 10, 14, 15, 30))
    private val invite =
        Invite(
            InviteKind.Invitation,
            "Review",
            place = null,
            time,
            movedFrom = null,
            elsewhere = null,
            repeat = null,
            organizer = "Martin",
            answer = null,
            stored = false,
            calendar = work,
            calendars = listOf(home, work),
            day = emptyList(),
        )

    @Test
    fun anAnswerShowsAtOnceAndARefusedOneCanBeTriedAgain() =
        runTest {
            val invites = SlowInvites(invite)
            val card = card(invites)
            card.answer(InviteAnswer.Accepted)
            assertEquals(InviteAnswer.Accepted, card.invite.answer)
            runCurrent()
            invites.settle(saved = false)
            runCurrent()
            assertNull(card.invite.answer)
            assertEquals(InviteAnswer.Accepted, card.unsent)
            card.retry()
            runCurrent()
            invites.settle(saved = true)
            runCurrent()
            assertEquals(InviteAnswer.Accepted, card.invite.answer)
            assertNull(card.unsent)
        }

    @Test
    fun anAnswerRefusedForAMovedMeetingShowsTheNewTimeToAnswer() =
        runTest {
            val invites = SlowInvites(invite)
            val card = card(invites)
            val noon = invite.copy(time = time.copy(start = LocalDateTime(2026, 10, 14, 12, 0)))
            invites.found = noon

            card.answer(InviteAnswer.Accepted)
            runCurrent()
            invites.settle(saved = false)
            runCurrent()

            assertEquals(noon, card.invite)
            assertNull(card.unsent)
        }

    @Test
    fun removeIsOfferedOnlyForAnEventThisDeviceAdded() =
        runTest {
            val invites = SlowInvites(invite.copy(stored = true))
            val effects = ReadEffects(ToastState(), { task -> launch { task() } }, CopiedCodes())
            val cards = InviteCards(invites, effects, added = { false })
            cards.load(source)
            val card = checkNotNull(cards.of("m1"))
            assertEquals(false, card.mayRemove)

            card.add()

            assertEquals(true, card.mayRemove)
            runCurrent()
            invites.settle(saved = true)
        }

    @Test
    fun ofQuickAnswersOnlyTheFirstAndTheLastAreSent() =
        runTest {
            val invites = SlowInvites(invite)
            val card = card(invites)
            card.answer(InviteAnswer.Accepted)
            runCurrent()
            card.answer(InviteAnswer.Maybe)
            card.answer(InviteAnswer.Declined)
            repeat(2) {
                runCurrent()
                invites.settle(saved = true)
            }
            runCurrent()
            assertEquals(listOf("null Accepted", "null Declined"), invites.sent)
            assertEquals(InviteAnswer.Declined, card.invite.answer)
        }

    @Test
    fun aCalendarPickedBeforeAnsweringWaitsForTheAnswer() =
        runTest {
            val invites = SlowInvites(invite)
            val card = card(invites)
            card.pick(home)
            runCurrent()
            assertEquals(emptyList(), invites.sent)
            card.answer(InviteAnswer.Accepted)
            runCurrent()
            invites.settle(saved = true)
            card.pick(work)
            runCurrent()
            assertEquals(listOf("home Accepted", "move work"), invites.sent)
            invites.settle(saved = true)
        }

    @Test
    fun aMoveThatGoesThroughDoesNotSendTheRefusedAnswerBeforeIt() =
        runTest {
            val invites = SlowInvites(invite.copy(stored = true))
            val card = card(invites)
            card.answer(InviteAnswer.Accepted)
            runCurrent()
            card.pick(home)
            invites.settle(saved = false)
            runCurrent()
            invites.settle(saved = true)
            runCurrent()

            assertEquals(listOf("null Accepted", "move home"), invites.sent)
            assertNull(card.invite.answer)
            assertEquals(home, card.invite.calendar)
            assertEquals(InviteAnswer.Accepted, card.unsent)
        }

    @Test
    fun anAnswerAfterASavedMoveLeavesTheEventWhereItNowIs() =
        runTest {
            val invites = SlowInvites(invite.copy(stored = true))
            val card = card(invites)
            card.pick(home)
            runCurrent()
            invites.settle(saved = true)
            card.answer(InviteAnswer.Accepted)
            runCurrent()
            invites.settle(saved = true)

            // Another app may have moved it on since, so the answer names no calendar.
            assertEquals(listOf("move home", "null Accepted"), invites.sent)
        }

    @Test
    fun theCardLooksAgainOnlyAfterTheDateSheetChangedTheCalendar() =
        runTest {
            val invites = SlowInvites(invite)
            val effects = ReadEffects(ToastState(), { task -> launch { task() } }, CopiedCodes())
            val cards = InviteCards(invites, effects)
            cards.load(source)
            cards.load(source)
            assertEquals(1, invites.finds)

            invites.found = invite.copy(stored = true)
            cards.load(source, changes = 1)

            assertEquals(2, invites.finds)
            assertEquals(true, cards.of("m1")?.invite?.stored)
        }

    @Test
    fun aLookThatFailedAfterAChangeIsTriedTheNextTime() =
        runTest {
            val invites = SlowInvites(invite)
            val effects = ReadEffects(ToastState(), { task -> launch { task() } }, CopiedCodes())
            val cards = InviteCards(invites, effects)
            cards.load(source)
            invites.found = null
            cards.load(source, changes = 1)

            invites.found = invite.copy(stored = true)
            cards.load(source, changes = 1)

            assertEquals(true, cards.of("m1")?.invite?.stored)
        }

    @Test
    fun theCardTellsWhatItPutInTheCalendar() =
        runTest {
            val invites = SlowInvites(invite)
            val effects = ReadEffects(ToastState(), { task -> launch { task() } }, CopiedCodes())
            val told = mutableListOf<Boolean>()
            val cards = InviteCards(invites, effects) { _, invite -> told += invite.stored }
            cards.load(source)
            val card = checkNotNull(cards.of("m1"))

            card.add()
            runCurrent()
            invites.settle(saved = true)
            // Moving it to another calendar adds and takes out nothing.
            card.pick(home)
            runCurrent()
            invites.settle(saved = true)
            runCurrent()
            card.remove()
            runCurrent()
            invites.settle(saved = false)
            runCurrent()

            assertEquals(listOf(true), told)
        }

    @Test
    fun datesNameBothDaysOnlyWhenThereAreTwo() {
        val dates = InviteDates(DateFormatter(DateFormatPreference.DayMonthYearDots), LocalDate(2026, 10, 12))
        val nextNight = LocalDateTime(2026, 10, 15, 1, 0)
        val midnight = LocalDateTime(2026, 10, 14, 0, 0)
        assertEquals("Wed 14 Oct, 14:00 to 15:30", dates.label(time))
        assertEquals("Wed 14 Oct, 14:00 to Thu 15 Oct, 1:00", dates.label(time.copy(end = nextNight)))
        val day = EventTime(midnight, LocalDateTime(2026, 10, 15, 0, 0), allDay = true)
        assertEquals("Wed 14 Oct", dates.label(day))
        assertEquals("Wed 14 Oct to Fri 16 Oct", dates.label(day.copy(end = LocalDateTime(2026, 10, 17, 0, 0))))
    }

    @Test
    fun aBlockOfALongerMeetingSaysBothItsDays() {
        val dates = InviteDates(DateFormatter(DateFormatPreference.DayMonthYearDots), LocalDate(2026, 10, 12))
        val longer = invite.copy(time = time.copy(end = LocalDateTime(2026, 10, 16, 10, 0)))

        assertEquals("14:00 to 15:30", invite.dayView(dates)?.invite?.time)
        assertEquals("Wed 14 Oct, 14:00 to Fri 16 Oct, 10:00", longer.dayView(dates)?.invite?.time)
    }

    private suspend fun TestScope.card(invites: SlowInvites): InviteCardState {
        val effects = ReadEffects(ToastState(), { task -> launch { task() } }, CopiedCodes())
        val cards = InviteCards(invites, effects)
        cards.load(source)
        return checkNotNull(cards.of("m1"))
    }
}

/** Finds [invite], and saves each change once [settle] says how it went. */
private class SlowInvites(
    invite: Invite,
) : Invites {
    val sent = mutableListOf<String>()
    var found: Invite? = invite
    var finds = 0
    private var outcome = CompletableDeferred<Boolean>()

    fun settle(saved: Boolean) {
        val current = outcome
        outcome = CompletableDeferred()
        current.complete(saved)
    }

    override suspend fun find(source: InviteFile) = found.also { finds++ }

    override suspend fun save(
        source: InviteFile,
        calendarId: String?,
        answer: InviteAnswer?,
        seen: Invite?,
    ) = send("$calendarId $answer")

    override suspend fun move(
        source: InviteFile,
        calendarId: String,
    ) = send("move $calendarId")

    override suspend fun remove(
        source: InviteFile,
        seen: Invite?,
    ) = send("remove")

    private suspend fun send(what: String): Boolean {
        sent += what
        return outcome.await()
    }
}
