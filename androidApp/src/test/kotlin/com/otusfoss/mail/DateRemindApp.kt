package com.otusfoss.mail

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.messages.presentation.MailClock
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.ReminderStore
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import org.junit.Assert.assertEquals
import kotlin.time.Clock

/** The whole app over a fake server, as the tests of Remind me on a deadline drive it through [compose]. */
internal class DateRemindApp(
    private val compose: AndroidComposeTestRule<*, MainActivity>,
    /** The clock the app follows. By default it stands still, so midnight cannot split a run. */
    private val clock: MailClock = Clock.System.now().let { now -> MailClock({ now }) },
) {
    val reminders = DeviceStore(InMemoryStringMapStore(), ReminderStore)
    val server = FakeFolderServer()

    /** A day to pay by, five days from now, on the clock the app follows. */
    val due = MailDate(DateKind.Due, clock.today.plus(DatePeriod(days = 5)), source = DateSource.Booking)

    /** Starts the app with [due] in the mail [dated], and waits until it is [showing] that text. */
    fun open(
        showing: String = "Welcome",
        dated: String = "m1",
    ): MailServices {
        val services = server.services(reminders = reminders, clock = clock)
        // A date the user set, which reading the mail's body again leaves alone.
        services.dates.kept.change(MessageKey("ada", dated), due, due)
        compose.show { App(services = services) }
        compose.waitForNode(hasText(showing))
        return services
    }

    fun openFromReminders() {
        button("Open navigation").performClick()
        compose.onNodeWithText("Reminders", useUnmergedTree = true).performClick()
        compose.waitForNode(hasText("Welcome"))
        compose.onNodeWithText("Welcome").performClick()
    }

    fun button(label: String) = compose.onNode(hasContentDescription(label) and hasClickAction())

    /** Remind me of the open mail's ⋯ menu, which comes after the line's and may be below its fold. */
    fun remindMeInTheMenu() {
        button("More actions").performClick()
        compose
            .onAllNodesWithText("Remind me")
            .onLast()
            .performScrollTo()
            .performClick()
    }

    /** Takes the open sheet's first row, which must bring the mail back at 8:00 the day before [date]. */
    fun chooseTheDayBefore(date: MailDate = due) {
        compose.onNodeWithText("The day before").performClick()
        compose.waitFor { reminders.read().size == 1 }
        val eight = date.day.plus(DatePeriod(days = -1)).atTime(LocalTime(hour = 8, minute = 0))
        assertEquals(millis(eight), waitingFor())
    }

    /** The time of the one reminder there is. */
    fun waitingFor(): Long? =
        reminders
            .read()
            .values
            .singleOrNull()
            ?.atMillis

    /** Picks [time] in the open sheet and taps Undo in the toast that follows. */
    fun chooseAndUndo(time: String) {
        compose.waitForNode(hasText(time))
        // Idling would run the toast's countdown to its end.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText(time).performClick()
        compose.waitFor {
            compose.mainClock.advanceTimeByFrame()
            compose.onAllNodes(hasText("Undo")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)
        compose.onNodeWithText("Undo").performClick()
        compose.mainClock.autoAdvance = true
    }

    /** What the line's second line says of the reminder. */
    fun lineText(): String =
        compose
            .onNode(hasText("Reminds you", substring = true) and isShown())
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .joinToString()

    fun millis(at: LocalDateTime) = at.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    /** Keeps a reminder of the mail for [at], set before the app starts, and returns its time. */
    fun waitingAt(at: LocalDateTime): Long {
        val atMillis = millis(at)
        val mail = MessageKey("ada", "m1")
        val setMillis = Clock.System.now().toEpochMilliseconds() - 1
        reminders.write(mapOf(mail to Reminder(mail.loginId, mail.emailId, atMillis, setMillis)))
        return atMillis
    }

    private companion object {
        /** Long enough for the message to close and the toast to arrive, well inside its countdown. */
        const val SETTLE_MILLIS = 1_000L
    }
}
