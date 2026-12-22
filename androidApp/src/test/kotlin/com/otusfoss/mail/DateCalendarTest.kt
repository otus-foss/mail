package com.otusfoss.mail

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.test.espresso.Espresso
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.dates.domain.DateLookup
import com.otusfoss.mail.core.dates.domain.DateSpan
import com.otusfoss.mail.core.dates.domain.EventState
import com.otusfoss.mail.core.dates.domain.PhoneCalendar
import com.otusfoss.mail.core.dates.presentation.DateEvents
import com.otusfoss.mail.core.messages.domain.MailMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DateCalendarTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val calendar = ScreenCalendar()
    private val toasts = ToastState()

    private fun open(
        message: MailMessage = DateScene.ticket,
        phone: PhoneCalendar? = null,
    ) {
        val dates = mailDates("ticket" to DateScene.concert, "bill" to DateScene.due)
        val events = DateEvents(dates, calendar, phone = phone)
        compose.showDated(message, dateContext(listOf(message), dates, toasts = toasts, events = events))
    }

    private fun shows(text: String) = compose.waitForNode(hasText(text))

    private fun absent(text: String) = compose.waitForNoNode(hasText(text))

    /** Taps [text] and waits for the toast [says], with the clock held so that its time does not run out. */
    private fun tapExpectingToast(
        text: String,
        says: String,
    ) {
        shows(text)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText(text).performClick()
        compose.waitFor {
            compose.mainClock.advanceTimeByFrame()
            toasts.messages.any { it.text == says }
        }
        compose.mainClock.autoAdvance = true
    }

    private fun tap(text: String) {
        shows(text)
        compose.onNodeWithText(text).performClick()
    }

    @Test
    fun anEventIsSavedFromItsStripWhichThenSaysSo() {
        open()

        tap(ADD)
        shows("Save")
        shows("Dein Ticket: Nachtfalter, live")
        shows("Personal")
        tap("Save")

        shows("In your calendar")
        absent(ADD)
        val entry = calendar.saved.single()
        assertEquals("Dein Ticket: Nachtfalter, live", entry.title)
        assertEquals("personal", entry.calendarId)
        assertEquals(LocalDate(2027, 3, 12), entry.span.firstDay)
    }

    @Test
    fun theStripsSheetLeavesAddingToTheStripsButton() {
        open()

        tap("Fri 12 Mar, 20:00")
        shows("Remove date")

        compose.onAllNodesWithText(ADD).assertCountEquals(1)
        compose.onAllNodesWithText(REMOVE).assertCountEquals(0)
    }

    @Test
    fun anEventTheCalendarHoldsIsRemovedFromItsSheet() {
        calendar.event = EventState.AtDate
        open()

        shows("In your calendar")
        absent(ADD)
        tap("Fri 12 Mar, 20:00")
        tap(REMOVE)

        shows(ADD)
        shows("In 47 days")
        absent("Remove date")
        assertEquals(1, calendar.removals)
    }

    @Test
    fun aDeadlineIsAddedFromItsSheetForTheWholeDay() {
        open(DateScene.bill)
        shows("In 5 days")
        compose.onAllNodesWithText(ADD).assertCountEquals(0)

        tap("Due Fri 29 Jan")
        tap(ADD)
        shows("Save")
        shows("Fri 29 Jan")
        tap("Save")

        shows("In your calendar")
        absent("Remove date")
        assertEquals(DateSpan.Days(DateScene.friday), calendar.saved.single().span)
    }

    @Test
    fun closingTheEventSheetSavesNothingAndGoesBackToTheDateSheet() {
        open(DateScene.bill)
        tap("Due Fri 29 Jan")
        tap(ADD)
        shows("Save")

        Espresso.pressBack()

        absent("Save")
        shows("Remove date")
        assertEquals(0, calendar.saved.size)
    }

    @Test
    fun aBlankTitleCannotBeSaved() {
        open()
        tap(ADD)
        shows("Save")

        compose.onNode(hasSetTextAction()).performTextClearance()

        compose.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun anAddThatFailsSaysSoAndTheButtonIsBack() {
        calendar.works = false
        open()

        tap(ADD)
        tapExpectingToast("Save", ADD_FAILED)

        shows(ADD)
        shows("In 47 days")
    }

    @Test
    fun aTapWaitsForTheCalendarsAnswer() {
        val answer = CompletableDeferred<Unit>()
        calendar.held = answer
        open()

        tap(ADD)
        compose.waitForIdle()
        absent("Save")
        compose.runOnUiThread { answer.complete(Unit) }

        shows("Save")
    }

    @Test
    fun aTapSaysSoWhenTheCalendarCannotBeReached() {
        calendar.failure = DateLookup.Unreachable
        open()

        tapExpectingToast(ADD, ADD_FAILED)

        absent("Save")
    }

    @Test
    fun aLoginWithoutACalendarOffersNothing() {
        calendar.failure = DateLookup.NoCalendars
        open()
        shows("In 47 days")
        absent(ADD)

        tap("Fri 12 Mar, 20:00")
        shows("Remove date")

        compose.onAllNodesWithText(ADD).assertCountEquals(0)
    }

    @Test
    fun aLoginWithoutACalendarAddsThroughThePhonesCalendarApp() {
        calendar.failure = DateLookup.NoCalendars
        val phone = ScreenPhone()
        open(phone = phone)

        tap(ADD)
        compose.waitFor { phone.asked.isNotEmpty() }
        compose.waitForIdle()

        assertEquals("Dein Ticket: Nachtfalter, live", phone.asked.single().first)
        assertEquals(
            LocalDate(2027, 3, 12),
            phone.asked
                .single()
                .second.firstDay,
        )
        absent("Save")
        shows("In 47 days")
        shows(ADD)
    }

    @Test
    fun aPhoneCalendarThatDoesNotOpenIsNoLongerOffered() {
        calendar.failure = DateLookup.ReadOnly
        val phone = ScreenPhone().apply { opens = false }
        open(phone = phone)

        tap(ADD)

        absent(ADD)
        shows("In 47 days")
    }

    private companion object {
        const val ADD = "Add to calendar"
        const val REMOVE = "Remove from calendar"
        const val ADD_FAILED = "Couldn't add it. Try again."
    }
}
