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
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailConversation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.ThreadEmail
import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.feature.read.domain.Deliveries
import com.otusfoss.mail.feature.read.domain.FailedDelivery
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ReadFolders
import com.otusfoss.mail.feature.read.presentation.ReadServices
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

    private fun tap(text: String) {
        shows(text)
        compose.onNodeWithText(text).performClick()
    }

    @Test
    fun anEventIsSavedFromItsLineWhichThenSaysSo() {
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
    fun theLinesSheetLeavesAddingToTheLinesButton() {
        open()

        tap("Fri 12 Mar, 20:00")
        shows("Remove date")

        compose.onAllNodesWithText(ADD).assertCountEquals(1)
        compose.onAllNodesWithText(REMOVE).assertCountEquals(0)
    }

    /** A reply's delivery failure takes the card, so the booking's date is a word with no button beside it. */
    @Test
    fun theDateWordsSheetOffersAddingWhenAFailureHasTheCard() {
        val booking = DateScene.ticket
        val reply = booking.copy(id = "reply", emailId = "reply", location = booking.location.copy(mailboxIds = SENT))
        val thread = listOf(reply, booking)
        val members = thread.map { ThreadMember(it.emailId, it.location.mailboxIds, "in") }
        val latest = ThreadEmail(reply.sender, emptyList(), reply.received)
        val joined = MailConversation("t2", thread.size, latest, thread.map { it.sender }, answered = true, members)
        val row = reply.copy(conversation = joined)
        val dates = mailDates("ticket" to DateScene.concert)
        compose.showDated(row, dateContext(thread, dates, events = DateEvents(dates, calendar)).undelivered())
        shows("Not delivered to Alex Doe")
        // The booking's own page, off screen, has its button all along.
        compose.onAllNodes(hasText(ADD) and isShown()).assertCountEquals(0)
        compose.waitForShown("Fri 12 Mar, 20:00").performClick()
        compose.waitForShown(ADD)
    }

    /** This Read view with a Sent folder, whose mail did not reach Alex. */
    private fun ReadContext.undelivered(): ReadContext {
        val sentFolder = MessageFolder("se", listOf("Sent"), role = MailboxRole.Sent)
        val failure = FailedDelivery(ReadViewFixtures.alex.address, reply = null)
        return ReadContext(
            loads,
            ReadFolders(of = { ReadViewFixtures.folders + sentFolder }, newFolder = null),
            privacy,
            ReadServices(
                services.newsletters,
                services.headers,
                services.edits,
                services.person,
                services.files,
                services.categories,
                services.sender,
                deliveries = Deliveries { listOf(failure) },
                events = services.events,
            ),
            effects,
            display,
            replies,
        )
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
        compose.tapExpectingToast("Save", ADD_FAILED, toasts)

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

        compose.tapExpectingToast(ADD, ADD_FAILED, toasts)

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
    fun aSavedMeetingOrSeriesIsNotOfferedForRemoval() {
        calendar.event = EventState.Elsewhere
        calendar.ours = false
        open()
        shows("In your calendar")

        tap("Fri 12 Mar, 20:00")
        shows("Remove date")

        compose.onAllNodesWithText(REMOVE).assertCountEquals(0)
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
    fun aPhoneCalendarThatDoesNotOpenSaysSoAndKeepsItsButton() {
        calendar.failure = DateLookup.ReadOnly
        val phone = ScreenPhone().apply { opens = false }
        open(phone = phone)

        compose.tapExpectingToast(ADD, ADD_FAILED, toasts)

        shows(ADD)
        shows("In 47 days")
    }

    private companion object {
        val SENT = setOf("se")
        const val ADD = "Add to calendar"
        const val REMOVE = "Remove from calendar"
        const val ADD_FAILED = "Couldn't add it. Try again."
    }
}
