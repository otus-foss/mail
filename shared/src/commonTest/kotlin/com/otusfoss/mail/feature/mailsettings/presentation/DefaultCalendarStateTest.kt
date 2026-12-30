package com.otusfoss.mail.feature.mailsettings.presentation

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.calendars.domain.CalendarChoice
import com.otusfoss.mail.feature.mailsettings.domain.DefaultCalendar
import com.otusfoss.mail.feature.mailsettings.domain.DefaultCalendars
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val HOME = CalendarChoice("home", "Home", null)
private val WORK = CalendarChoice("work", "Work", null)
private val TEAM = CalendarChoice("team", "Team", null)

/** Accounts whose default is Work, with a server that can refuse, lag, or be out of reach. */
private class FakeDefaultCalendars : DefaultCalendars {
    val defaults = mutableMapOf("ada" to "work", "ruby" to "work")
    val sent = mutableListOf<Pair<String, String>>()
    var refuses = false
    var down = false

    /** While set, saves wait for it. */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun read(loginId: String): DefaultCalendar? = if (down) null else now(loginId)

    override suspend fun set(
        loginId: String,
        calendarId: String,
    ): DefaultCalendar? {
        sent += loginId to calendarId
        gate?.await()
        if (down) return null
        if (!refuses) defaults[loginId] = calendarId
        return now(loginId)
    }

    private fun now(loginId: String): DefaultCalendar {
        val id = defaults[loginId]
        val calendars = listOf(HOME, WORK, TEAM)
        return DefaultCalendar(calendars, calendars.firstOrNull { it.id == id } ?: HOME, isSet = id != null)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultCalendarStateTest {
    private val server = FakeDefaultCalendars()
    private val toasts = ToastState()
    private val sent = mutableListOf<String>()

    private fun TestScope.loaded(): DefaultCalendarState {
        val state = DefaultCalendarState(server, this, toasts) { sent += it }
        state.refresh(listOf("ada", "ruby"))
        advanceUntilIdle()
        return state
    }

    private fun DefaultCalendarState.chosen(loginId: String) = get(loginId)?.chosen

    @Test
    fun aPickShowsAtOnceAndLeavesTheOtherAccountAlone() =
        runTest {
            val state = loaded()

            state.pick("ada", HOME)

            assertEquals(HOME, state.chosen("ada"))
            advanceUntilIdle()
            assertEquals(listOf("ada" to "home"), server.sent)
            assertEquals(WORK, state.chosen("ruby"))
            assertEquals(listOf("ada"), sent)
            assertTrue(toasts.messages.isEmpty())
        }

    @Test
    fun aPickTheServerDoesNotTakeGoesBackAndCanBeTriedAgain() =
        runTest {
            val state = loaded()
            server.refuses = true

            state.pick("ada", HOME)
            advanceUntilIdle()

            assertEquals(WORK, state.chosen("ada"))
            assertEquals("Couldn't save the default calendar", toasts.messages.single().text)
            server.refuses = false
            toasts.messages
                .single()
                .action
                ?.onClick
                ?.invoke()
            advanceUntilIdle()
            assertEquals(HOME, state.chosen("ada"))
            assertTrue(toasts.messages.isEmpty())
        }

    @Test
    fun aServerOutOfReachPutsTheOldCalendarBack() =
        runTest {
            val state = loaded()
            server.down = true

            state.pick("ada", HOME)
            advanceUntilIdle()

            assertEquals(WORK, state.chosen("ada"))
            assertEquals(1, toasts.messages.size)
        }

    @Test
    fun onlyTheLastOfSeveralQuickPicksStays() =
        runTest {
            val state = loaded()
            server.gate = CompletableDeferred()

            state.pick("ada", HOME)
            advanceUntilIdle()
            state.pick("ada", TEAM)
            state.refresh(listOf("ada"))
            advanceUntilIdle()
            assertEquals(TEAM, state.chosen("ada"))
            server.gate?.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf("ada" to "home", "ada" to "team"), server.sent)
            assertEquals(TEAM, state.chosen("ada"))
            assertEquals("team", server.defaults["ada"])
        }

    @Test
    fun pickingTheFallbackMakesItTheDefaultAndPickingTheDefaultSendsNothing() =
        runTest {
            server.defaults.remove("ada")
            val state = loaded()

            state.pick("ruby", WORK)
            state.pick("ada", HOME)
            advanceUntilIdle()

            assertEquals(listOf("ada" to "home"), server.sent)
        }

    @Test
    fun aReadShowsWhatAnotherAppSetAndKeepsItWhileTheServerIsOut() =
        runTest {
            val state = loaded()

            server.defaults["ada"] = "team"
            state.refresh(listOf("ada"))
            advanceUntilIdle()
            server.down = true
            state.refresh(listOf("ada"))
            advanceUntilIdle()

            assertEquals(TEAM, state.chosen("ada"))
        }
}
