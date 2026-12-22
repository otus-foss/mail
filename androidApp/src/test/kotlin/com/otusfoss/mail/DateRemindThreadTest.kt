package com.otusfoss.mail

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Clock
import kotlin.time.Instant

/** Remind me on a deadline through the whole app, for a conversation of more than one mail. */
@RunWith(RobolectricTestRunner::class)
class DateRemindThreadTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app = DateRemindApp(compose)
    private val server = app.server

    /** The date a later mail moves [DateRemindApp.due] to. */
    private val moved = app.due.copy(day = app.due.day.plus(DatePeriod(days = 10)))

    @Test
    fun theReminderOfAnOlderMailsDateIsOneForTheWholeConversation() {
        server.replies["m0"] = OLDER
        val services = app.open(dated = "m0")
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("In 5 days"))
        compose.onNodeWithText("Remind me").performClick()
        app.chooseTheDayBefore()
        val eight =
            app.due.day
                .plus(DatePeriod(days = -1))
                .atTime(LocalTime(hour = 8, minute = 0))
        compose.waitForNode(hasText("Your inbox is empty"))

        // A reply brings the conversation back, so its row is another mail than the reminder's.
        server.replies["m2"] = Instant.fromEpochSeconds(Clock.System.now().epochSeconds + 1).toString()
        // Mail asks the server for news when it comes back to the screen.
        services.visibility.hide()
        compose.waitForIdle()
        services.visibility.show()
        compose.waitForNode(hasText("Welcome"))
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText(", 8:00", substring = true))
        val line = app.stripText()
        turnToTheOlderMail(to = 2)
        assertEquals(line, app.stripText())
        turnToTheOlderMail(to = 1)
        assertEquals(line, app.stripText())

        compose.onNodeWithText("Change").performClick()
        app.chooseAndUndo("Tomorrow morning")
        compose.waitFor { app.waitingFor() == app.millis(eight) }
        compose.waitForNode(hasText("Welcome"))
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText(", 8:00", substring = true))
        assertEquals(line, app.stripText())

        // The list reads the date off its row, which is the newest mail.
        back()
        compose.waitForNode(hasText("Welcome"))
        compose.onNodeWithText("Welcome").performTouchInput { longClick() }
        app.button("All actions").performClick()
        compose.onNodeWithText("Remind me").performClick()
        compose.waitForNode(hasText("The day before"))
    }

    @Test
    fun theStripsSheetNamesTheDayBeforeTheDateOfAMailNewerThanTheList() {
        server.replies["m0"] = OLDER
        arriveAfterTheList(app.open(), moved)
        compose.waitForNode(hasText("In 15 days"))
        compose.onNodeWithText("Remind me").performClick()
        app.chooseTheDayBefore(moved)
    }

    @Test
    fun theOpenMailsMenuNamesTheSameDayAsItsStrip() {
        server.replies["m0"] = OLDER
        arriveAfterTheList(app.open(), moved)
        compose.waitForNode(hasText("In 15 days"))
        app.remindMeInTheMenu()
        app.chooseTheDayBefore(moved)
    }

    @Test
    fun aStripWithNoDateLeavesTheDayBeforeOutThoughTheListHadOne() {
        app.open()
        server.folders += """{"id": "j", "name": "Junk", "role": "junk"}"""
        server.alsoIn += "j"
        compose.onNodeWithText("Welcome").performClick()
        compose.waitForNode(hasText("Hello", substring = true))
        compose.waitForIdle()
        compose.onNodeWithText("In 5 days").assertDoesNotExist()
        app.remindMeInTheMenu()

        compose.waitForNode(hasText("Tomorrow morning"))
        compose.onNodeWithText("The day before").assertDoesNotExist()
    }

    /** Lets a newer mail that names [date] reach the conversation once the list is up, then opens it. */
    private fun arriveAfterTheList(
        services: MailServices,
        date: MailDate,
    ) {
        services.dates.kept.change(MessageKey("ada", "m2"), date, date)
        server.refuseQueries = true
        server.replies["m2"] = NEWER
        compose.onNodeWithText("Welcome").performClick()
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /** Swipes the thread strip to the next older mail, which is message [to] of the three. */
    private fun turnToTheOlderMail(to: Int) {
        val from = "message ${to + 1} of 3"
        compose.onNode(hasContentDescription(from, substring = true)).performTouchInput { swipeLeft() }
        compose.waitForNode(hasContentDescription("message $to of 3", substring = true))
    }

    private companion object {
        const val OLDER = "2026-10-01T09:30:00Z"
        const val NEWER = "2026-10-06T09:30:00Z"
    }
}
