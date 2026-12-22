package com.otusfoss.mail

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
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
import kotlinx.datetime.todayIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Clock
import java.util.TimeZone as JavaTimeZone

/**
 * Remind me on a deadline through the whole app: the strip and the Reminders page show and change the
 * one reminder of the conversation.
 */
@RunWith(RobolectricTestRunner::class)
class DateRemindFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val reminders = DeviceStore(InMemoryStringMapStore(), ReminderStore)
    private val server = FakeFolderServer()

    /** A day to pay by, five days from now, on the clock the app follows. */
    private val due =
        MailDate(
            DateKind.Due,
            Clock.System.todayIn(TimeZone.currentSystemDefault()).plus(DatePeriod(days = 5)),
            source = DateSource.Booking,
        )

    @Test
    fun theStripSetsChangesAndRemovesTheOneReminder() {
        open()
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("In 5 days"))
        compose.onNodeWithText("Remind me").performClick()
        compose.onNodeWithText("Tomorrow morning").performClick()
        compose.waitFor { reminders.read().size == 1 }
        compose.waitForNode(hasText("Your inbox is empty"))

        openFromReminders()
        compose.waitForNode(hasText("Reminds you", substring = true))
        compose.onNodeWithText("Change").performClick()
        compose.onNodeWithText("Remove reminder").performClick()
        compose.waitFor { reminders.read().isEmpty() }

        compose.waitForNode(hasText("No reminders"))
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForNode(hasText("Welcome"))
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("In 5 days"))
        compose.onNodeWithText("Remind me").assertExists()
    }

    @Test
    fun undoInTheToastBringsTheStripBackToRemindMe() {
        open()
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("In 5 days"))
        compose.onNodeWithText("Remind me").performClick()
        chooseAndUndo("Tomorrow morning")

        compose.waitForNode(hasText("Welcome"))
        assertTrue(reminders.read().isEmpty())
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("In 5 days"))
        compose.onNodeWithText("Remind me").assertExists()
    }

    @Test
    fun undoInTheToastBringsTheEarlierTimeBackToTheStrip() {
        val earlier = waitingAt(due.day.plus(DatePeriod(days = -2)).atTime(LocalTime(hour = 9, minute = 0)))
        open(showing = "Your inbox is empty")
        openFromReminders()
        compose.waitForNode(hasText("Reminds you", substring = true))
        val line = stripText()
        compose.onNodeWithText("Change").performClick()
        chooseAndUndo("Tomorrow morning")

        compose.waitFor {
            reminders
                .read()
                .values
                .single()
                .atMillis == earlier
        }
        compose.waitForNode(hasText("Welcome"))
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("Reminds you", substring = true))
        assertEquals(line, stripText())
        compose.onNodeWithText("Change").assertExists()
    }

    @Test
    fun theOpenStripsTimeFollowsAChangeOfTimeZone() {
        val home = JavaTimeZone.getDefault()
        try {
            JavaTimeZone.setDefault(JavaTimeZone.getTimeZone("GMT"))
            waitingAt(due.day.plus(DatePeriod(days = -2)).atTime(LocalTime(hour = 9, minute = 0)))
            val services = open(showing = "Your inbox is empty")
            openFromReminders()
            compose.waitForNode(hasText(", 9:00", substring = true))

            JavaTimeZone.setDefault(JavaTimeZone.getTimeZone("GMT+02:00"))
            // Mail reads the clock and its zone again when it comes back to the screen.
            services.visibility.hide()
            compose.waitForIdle()
            services.visibility.show()

            compose.waitForNode(hasText(", 11:00", substring = true))
        } finally {
            JavaTimeZone.setDefault(home)
        }
    }

    @Test
    fun theStripsSheetSetsTheDayBefore() {
        open()
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("In 5 days"))
        compose.onNodeWithText("Remind me").performClick()
        chooseTheDayBefore(due)
    }

    @Test
    fun theStripsSheetNamesTheDayBeforeTheDateOfAMailNewerThanTheList() {
        server.replies["m0"] = "2026-10-01T09:30:00Z"
        val services = open()
        val moved = due.copy(day = due.day.plus(DatePeriod(days = 10)))
        arriveAfterTheList(services, moved)
        compose.waitForNode(hasText("In 15 days"))
        compose.onNodeWithText("Remind me").performClick()
        chooseTheDayBefore(moved)
    }

    @Test
    fun theOpenMailsMenuNamesTheSameDayAsItsStrip() {
        server.replies["m0"] = "2026-10-01T09:30:00Z"
        val services = open()
        val moved = due.copy(day = due.day.plus(DatePeriod(days = 10)))
        arriveAfterTheList(services, moved)
        compose.waitForNode(hasText("In 15 days"))
        remindMeInTheMenu()
        chooseTheDayBefore(moved)
    }

    @Test
    fun aStripWithNoDateLeavesTheDayBeforeOutThoughTheListHadOne() {
        open()
        server.folders += """{"id": "j", "name": "Junk", "role": "junk"}"""
        server.alsoIn += "j"
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("Hello", substring = true))
        compose.waitForIdle()
        compose.onNodeWithText("In 5 days").assertDoesNotExist()
        remindMeInTheMenu()

        compose.waitForNode(hasText("Tomorrow morning"))
        compose.onNodeWithText("The day before").assertDoesNotExist()
    }

    @Test
    fun theSheetOpenedFromTheListLeadsWithTheDayBeforeToo() {
        open()
        compose.onNodeWithText("Welcome").performTouchInput { longClick() }
        button("All actions").performClick()
        compose.onNodeWithText("Remind me").performClick()

        compose.waitForNode(hasText("The day before"))
    }

    /** Lets a newer mail that names [date] reach the conversation once the list is up, then opens it. */
    private fun arriveAfterTheList(
        services: MailServices,
        date: MailDate,
    ) {
        services.dates.kept.change(MessageKey("ada", "m2"), date, date)
        server.refuseQueries = true
        server.replies["m2"] = "2026-10-06T09:30:00Z"
        compose.onNodeWithText("Welcome").performClick()
    }

    /** Remind me of the open mail's ⋯ menu, which comes after the strip's and may be below its fold. */
    private fun remindMeInTheMenu() {
        button("More actions").performClick()
        compose
            .onAllNodesWithText("Remind me")
            .onLast()
            .performScrollTo()
            .performClick()
    }

    /** Takes the open sheet's first row, which must bring the mail back at 8:00 the day before [date]. */
    private fun chooseTheDayBefore(date: MailDate) {
        compose.onNodeWithText("The day before").performClick()
        compose.waitFor { reminders.read().size == 1 }
        val eight = date.day.plus(DatePeriod(days = -1)).atTime(LocalTime(hour = 8, minute = 0))
        assertEquals(
            millis(eight),
            reminders
                .read()
                .values
                .single()
                .atMillis,
        )
    }

    /** Keeps a reminder of the mail for [at], set before the app starts, and returns its time. */
    private fun waitingAt(at: LocalDateTime): Long {
        val atMillis = millis(at)
        val mail = MessageKey("ada", "m1")
        val setMillis = Clock.System.now().toEpochMilliseconds() - 1
        reminders.write(mapOf(mail to Reminder(mail.loginId, mail.emailId, atMillis, setMillis)))
        return atMillis
    }

    private fun millis(at: LocalDateTime) = at.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    /** Picks [time] in the open sheet and taps Undo in the toast that follows. */
    private fun chooseAndUndo(time: String) {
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

    private fun stripText() =
        compose
            .onNode(hasText("Reminds you", substring = true))
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .joinToString()

    private fun openFromReminders() {
        button("Open navigation").performClick()
        compose.onNodeWithText("Reminders", useUnmergedTree = true).performClick()
        compose.waitForNode(hasText("Welcome"))
        compose.onNodeWithText("Welcome").performClick()
    }

    private fun open(showing: String = "Welcome"): MailServices {
        val services = server.services(reminders = reminders)
        // A date the user set, which reading the mail's body again leaves alone.
        services.dates.kept.change(MessageKey("ada", "m1"), due, due)
        compose.show { App(services = services) }
        compose.waitForNode(hasText(showing))
        return services
    }

    private fun button(label: String) = compose.onNode(hasContentDescription(label) and hasClickAction())

    private companion object {
        /** Long enough for the message to close and the toast to arrive, well inside its countdown. */
        const val SETTLE_MILLIS = 1_000L
    }
}
