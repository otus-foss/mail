package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class HeldAnswersTest {
    private val toasts = ToastState()
    private val shown = MutableStateFlow(true)
    private lateinit var work: CoroutineScope
    private val answers = HeldAnswers(toasts, { task -> work.launch { task() } }, shown)
    private val invites = SavingInvites()
    private val source = InviteFile(mailMessage("m1"), MailAttachment("invite.ics", "text/calendar", 900, "ics"))

    private fun TestScope.cards(): InviteCards {
        work = backgroundScope
        return InviteCards(
            invites,
            ReadEffects(toasts, { task -> work.launch { task() } }, CopiedCodes(), answers = answers),
        )
    }

    private suspend fun InviteCards.card(): InviteCardState {
        load(source)
        return checkNotNull(of("m1"))
    }

    private val toast: ToastMessage get() = toasts.messages.last()

    @Test
    fun anAnswerIsSentOnceItsToastGoes() =
        runTest {
            val card = cards().card()
            card.answer(InviteAnswer.Accepted)
            runCurrent()
            assertEquals("Invitation accepted", toast.text)
            assertEquals(emptyList(), invites.sent)

            toast.onClose?.invoke()
            runCurrent()

            assertEquals(listOf(InviteAnswer.Accepted), invites.sent)
            assertEquals(InviteAnswer.Accepted, card.invite.answer)
        }

    @Test
    fun undoTakesTheAnswerBackAndSendsNothing() =
        runTest {
            val card = cards().card()
            card.answer(InviteAnswer.Declined)
            val declined = toast

            declined.action?.onClick()
            declined.onClose?.invoke()
            runCurrent()

            assertNull(card.invite.answer)
            assertEquals(false, card.invite.stored)
            assertEquals(emptyList(), invites.sent)
        }

    @Test
    fun aToastThatIsLeavingNeverSendsOrUndoesTheAnswerAfterIt() =
        runTest {
            val card = cards().card()
            card.answer(InviteAnswer.Accepted)
            val accepted = toast
            card.answer(InviteAnswer.Maybe)

            accepted.onClose?.invoke()
            accepted.action?.onClick()
            runCurrent()
            assertEquals(emptyList(), invites.sent)
            assertEquals(InviteAnswer.Maybe, card.invite.answer)
            assertEquals("Marked as maybe", toasts.messages.single().text)

            toast.onClose?.invoke()
            runCurrent()
            assertEquals(listOf(InviteAnswer.Maybe), invites.sent)
        }

    @Test
    fun aMailOpenedAgainStillShowsTheAnswerThatWaits() =
        runTest {
            val card = cards().card()
            card.answer(InviteAnswer.Accepted)

            val reopened = cards().card()
            assertSame(card, reopened)
            toast.action?.onClick()

            assertNull(reopened.invite.answer)
            assertEquals(1, invites.finds)
        }

    @Test
    fun answersAreSentWhenTheAppStaysHidden() =
        runTest {
            cards().card().answer(InviteAnswer.Accepted)
            advanceTimeBy(10.seconds)
            assertEquals(emptyList(), invites.sent)

            shown.value = false
            advanceTimeBy(5.seconds)
            assertEquals(emptyList(), invites.sent)
            advanceTimeBy(2.seconds)

            assertEquals(listOf(InviteAnswer.Accepted), invites.sent)
            assertEquals(emptyList(), toasts.messages)
        }
}

/** Finds one unanswered invitation and saves every answer. */
private class SavingInvites : Invites {
    val sent = mutableListOf<InviteAnswer>()
    var finds = 0
    private val work = CalendarChoice("work", "Work", color = null)

    override suspend fun find(source: InviteFile): Invite {
        finds++
        return Invite(
            InviteKind.Invitation,
            "Review",
            place = null,
            EventTime(LocalDateTime(2026, 10, 14, 14, 0), LocalDateTime(2026, 10, 14, 15, 30)),
            movedFrom = null,
            elsewhere = null,
            repeat = null,
            organizer = "Martin",
            answer = null,
            stored = false,
            calendar = work,
            calendars = listOf(work),
            day = emptyList(),
        )
    }

    override suspend fun save(
        source: InviteFile,
        calendarId: String,
        answer: InviteAnswer?,
    ): Boolean = sent.add(checkNotNull(answer))

    override suspend fun move(
        source: InviteFile,
        calendarId: String,
    ) = true

    override suspend fun remove(source: InviteFile) = true
}
