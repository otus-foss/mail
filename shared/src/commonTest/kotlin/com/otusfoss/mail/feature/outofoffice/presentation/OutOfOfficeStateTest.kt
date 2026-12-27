package com.otusfoss.mail.feature.outofoffice.presentation

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.feature.outofoffice.domain.AccountReply
import com.otusfoss.mail.feature.outofoffice.domain.OutOfOfficeReply
import com.otusfoss.mail.feature.outofoffice.domain.OutOfOfficeRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class OutOfOfficeStateTest {
    private val today = LocalDate(2026, 10, 31)
    private val toasts = ToastState()
    private val server = FakeReplies()

    private fun TestScope.state(vararg replies: Pair<String, OutOfOfficeReply?>): OutOfOfficeState {
        server.stored += replies
        return OutOfOfficeState(server, backgroundScope, toasts) { today }.also {
            it.refresh()
            runCurrent()
        }
    }

    @Test
    fun aMessageSavesOnceAfterAPauseInTyping() =
        runTest {
            val state = state("ada" to OutOfOfficeReply())
            listOf("I", "I'm", "I'm away").forEach {
                state.type("ada", it)
                advanceTimeBy(MESSAGE_PAUSE_MILLIS / 2)
            }
            assertTrue(server.saves.isEmpty())
            advanceTimeBy(MESSAGE_PAUSE_MILLIS)
            assertEquals(listOf("I'm away"), server.saves.map { it.message })
        }

    @Test
    fun leavingThePageSavesTheMessageAtOnce() =
        runTest {
            val state = state("ada" to OutOfOfficeReply())
            state.type("ada", "I'm away")
            state.leave("ada")
            runCurrent()
            assertEquals(listOf("I'm away"), server.saves.map { it.message })
            advanceTimeBy(2 * MESSAGE_PAUSE_MILLIS)
            assertEquals(1, server.saves.size)
        }

    @Test
    fun anEmptiedMessageWaitsAndLeavingWithoutOneTurnsTheReplyOff() =
        runTest {
            val state = state("ada" to AWAY)
            state.type("ada", "")
            advanceTimeBy(2 * MESSAGE_PAUSE_MILLIS)
            assertTrue(server.saves.isEmpty())
            state.leave("ada")
            runCurrent()
            assertEquals(listOf(AWAY.copy(enabled = false, message = "")), server.saves)
        }

    @Test
    fun turningOnAnEndedReplyDropsItsDates() =
        runTest {
            val state = state("ada" to AWAY.copy(lastDay = LocalDate(2026, 10, 30)))
            state.turn("ada", on = true)
            runCurrent()
            assertEquals(listOf(AWAY.copy(lastDay = null)), server.saves)
        }

    @Test
    fun newDatesDoNotTurnAnEndedReplyOn() =
        runTest {
            val state = state("ada" to AWAY.copy(lastDay = LocalDate(2026, 10, 30)))
            val next = LocalDate(2026, 12, 24)
            state.setDays("ada", next, next)
            runCurrent()
            assertEquals(listOf(AWAY.copy(enabled = false, firstDay = next, lastDay = next)), server.saves)
        }

    @Test
    fun aFailureShowsWhatTheServerHasAndRetryTriesAgain() =
        runTest {
            val off = AWAY.copy(enabled = false)
            val state = state("ada" to off)
            server.fails = true
            state.turn("ada", on = true)
            assertTrue(state.accounts.reply("ada")?.enabled == true, "The switch moves at once")
            runCurrent()
            assertEquals(off, state.accounts.reply("ada"))
            val toast = toasts.messages.single()
            assertEquals("Couldn't turn on the reply", toast.text)
            assertTrue(toast.sticky)

            server.fails = false
            toast.action?.onClick?.invoke()
            runCurrent()
            assertEquals(AWAY, state.accounts.reply("ada"))
            assertEquals(AWAY, server.stored["ada"])
            assertTrue(toasts.messages.isEmpty())
            assertEquals(2, state.turnedOn, "Each try may have rewritten the rules script")
        }

    @Test
    fun aFailedMessageStaysAsTyped() =
        runTest {
            val state = state("ada" to AWAY)
            server.fails = true
            state.type("ada", "Back soon")
            state.leave("ada")
            runCurrent()
            assertEquals("Back soon", state.accounts.reply("ada")?.message)
            assertEquals("Couldn't save the reply", toasts.messages.single().text)
            state.refresh()
            runCurrent()
            assertEquals(
                "Back soon",
                state.accounts.reply("ada")?.message,
                "A refresh keeps text the server does not have",
            )
        }

    @Test
    fun turningOffThatFailsSaysSo() =
        runTest {
            val state = state("ada" to AWAY)
            server.fails = true
            state.turn("ada", on = false)
            assertFalse(state.accounts.reply("ada")?.enabled == true)
            runCurrent()
            assertEquals(AWAY, state.accounts.reply("ada"))
            assertEquals("Couldn't turn off the reply", toasts.messages.single().text)
        }

    @Test
    fun aReadThatBeganBeforeAnEditDoesNotUndoIt() =
        runTest {
            val state = state("ada" to AWAY)
            val slow = CompletableDeferred<Unit>()
            server.beforeRead = slow
            state.refresh()
            runCurrent()
            state.turn("ada", on = false)
            runCurrent()
            slow.complete(Unit)
            runCurrent()
            assertFalse(state.accounts.reply("ada")?.enabled == true)
        }

    @Test
    fun turningOffAfterALostAnswerIsStillSent() =
        runTest {
            val state = state("ada" to AWAY.copy(enabled = false))
            server.losesAnswers = true
            val slow = CompletableDeferred<Unit>()
            server.beforeSave = slow
            state.turn("ada", on = true)
            runCurrent()
            state.turn("ada", on = false)
            slow.complete(Unit)
            runCurrent()

            assertEquals(listOf(true, false), server.saves.map { it.enabled })
            assertFalse(server.stored.getValue("ada")!!.enabled)
        }

    @Test
    fun aSlowReadDoesNotBringBackARemovedAccount() =
        runTest {
            val state = state("ada" to AWAY)
            val slow = CompletableDeferred<Unit>()
            server.beforeRead = slow
            state.refresh()
            runCurrent()
            server.stored.clear()
            server.beforeRead = null
            state.refresh()
            runCurrent()
            slow.complete(Unit)
            runCurrent()

            assertTrue(state.accounts.isEmpty())
        }

    @Test
    fun anAccountThatCannotBeReadKeepsWhatItShowedOrStaysHidden() =
        runTest {
            val state = state("ada" to AWAY, "bob" to null)
            assertEquals(listOf("ada"), state.accounts.map { it.id })
            server.stored["ada"] = null
            state.refresh()
            runCurrent()
            assertEquals(AWAY, state.accounts.reply("ada"))
        }

    @Test
    fun anAccountAddedAgainComesBack() =
        runTest {
            val state = state("ada" to AWAY)
            server.stored.clear()
            state.refresh()
            runCurrent()
            assertTrue(state.accounts.isEmpty())
            server.stored["ada"] = AWAY.copy(message = "Back soon")
            state.refresh()
            runCurrent()
            assertEquals("Back soon", state.accounts.reply("ada")?.message)
        }

    @Test
    fun theSettingsRowNamesWhoIsAway() =
        runTest {
            val dates = DateFormatter(DateFormatPreference.YearMonthDayDashes)
            val state = state("Company A" to AWAY, "Studio B" to OutOfOfficeReply())
            assertEquals("Company A until Nov 13", state.summary(dates, today))
            state.turn("Studio B", on = true)
            assertEquals("Company A until Nov 13, Studio B until I turn it off", state.summary(dates, today))
            state.turn("Company A", on = false)
            state.turn("Studio B", on = false)
            assertEquals("Off", state.summary(dates, today))
        }

    @Test
    fun anOnlyAccountGoesWithoutItsName() =
        runTest {
            val dates = DateFormatter(DateFormatPreference.YearMonthDayDashes)
            assertEquals("Until Nov 13", state("Company A" to AWAY).summary(dates, today))
        }

    private class FakeReplies : OutOfOfficeRepository {
        val stored = mutableMapOf<String, OutOfOfficeReply?>()
        val saves = mutableListOf<OutOfOfficeReply>()
        var fails = false

        /** The first save reaches the server, but neither its answer nor the read after it comes back. */
        var losesAnswers = false
        var beforeRead: CompletableDeferred<Unit>? = null
        var beforeSave: CompletableDeferred<Unit>? = null

        override suspend fun replies(): List<AccountReply> {
            val read = stored.map { (id, reply) -> AccountReply(id, id, reply) }
            beforeRead?.await()
            return read
        }

        override suspend fun reply(accountId: String): OutOfOfficeReply? = stored[accountId].takeUnless { losesAnswers }

        override suspend fun keepsRules(accountId: String): Boolean = true

        override suspend fun save(
            accountId: String,
            saved: OutOfOfficeReply,
            reply: OutOfOfficeReply,
        ): Boolean {
            beforeSave?.await()
            if (fails) return false
            assertEquals(stored[accountId], saved)
            saves += reply
            stored[accountId] = reply
            return !losesAnswers || saves.size > 1
        }
    }

    private companion object {
        val AWAY =
            OutOfOfficeReply(
                enabled = true,
                lastDay = LocalDate(2026, 11, 13),
                message = "I'm away",
            )
    }
}
