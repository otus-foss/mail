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
    private val toasts = ToastState()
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
            closeToast()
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
    fun ofQuickAnswersOnlyTheFirstAndTheLastAreSent() =
        runTest {
            val invites = SlowInvites(invite)
            val card = card(invites)
            card.send(InviteAnswer.Accepted)
            runCurrent()
            card.send(InviteAnswer.Maybe)
            card.send(InviteAnswer.Declined)
            repeat(2) {
                runCurrent()
                invites.settle(saved = true)
            }
            runCurrent()
            assertEquals(listOf("work Accepted", "work Declined"), invites.sent)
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
            closeToast()
            runCurrent()
            invites.settle(saved = true)
            card.pick(work)
            runCurrent()
            assertEquals(listOf("home Accepted", "move work"), invites.sent)
            invites.settle(saved = true)
        }

    @Test
    fun aCalendarPickedWhileTheAnswerWaitsGoesOutWithIt() =
        runTest {
            val invites = SlowInvites(invite)
            val card = card(invites)
            card.answer(InviteAnswer.Accepted)
            card.pick(home)
            runCurrent()
            assertEquals(emptyList(), invites.sent)
            closeToast()
            runCurrent()
            invites.settle(saved = true)
            runCurrent()
            assertEquals(listOf("home Accepted"), invites.sent)
            assertEquals(home, card.invite.calendar)
        }

    @Test
    fun aRefusedAnswerLeavesTheNewerOneThatWaits() =
        runTest {
            val invites = SlowInvites(invite)
            val card = card(invites)
            card.answer(InviteAnswer.Accepted)
            closeToast()
            runCurrent()
            card.answer(InviteAnswer.Declined)
            invites.settle(saved = false)
            runCurrent()
            assertEquals(InviteAnswer.Declined, card.invite.answer)
            assertNull(card.unsent)
        }

    @Test
    fun theCardLooksAgainOnlyAfterTheDateSheetChangedTheCalendar() =
        runTest {
            val invites = SlowInvites(invite)
            val cards = InviteCards(invites, effects())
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
            val cards = InviteCards(invites, effects())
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
            val told = mutableListOf<Boolean>()
            val cards = InviteCards(invites, effects()) { _, invite -> told += invite.stored }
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

    /** Lets the toast of the last answer go, as when its time is up. */
    private fun closeToast() {
        toasts.messages
            .last()
            .onClose
            ?.invoke()
    }

    private suspend fun TestScope.card(invites: SlowInvites): InviteCardState {
        val cards = InviteCards(invites, effects())
        cards.load(source)
        return checkNotNull(cards.of("m1"))
    }

    /** Runs in the background, so a test may end while an answer still waits. */
    private fun TestScope.effects() = ReadEffects(toasts, { task -> backgroundScope.launch { task() } }, CopiedCodes())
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
        calendarId: String,
        answer: InviteAnswer?,
    ) = send("$calendarId $answer")

    override suspend fun move(
        source: InviteFile,
        calendarId: String,
    ) = send("move $calendarId")

    override suspend fun remove(source: InviteFile) = send("remove")

    private suspend fun send(what: String): Boolean {
        sent += what
        return outcome.await()
    }
}
