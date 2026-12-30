package com.otusfoss.mail

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.dates.domain.EventState
import com.otusfoss.mail.core.dates.presentation.DateEvents
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.feature.read.domain.Invite
import com.otusfoss.mail.feature.read.domain.Invites
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DateTicketTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val calendar = ScreenCalendar()
    private val files = ScreenFiles()
    private val toasts = ToastState()
    private val dayBefore = LocalDate(2027, 3, 11)

    /** The mails whose body was asked for, once for each request. */
    private val loaded = mutableListOf<String>()

    /** While set, a body waits for it. */
    private var held: CompletableDeferred<Unit>? = null

    private fun open(
        attached: List<String> = listOf("ticket.pdf"),
        today: LocalDate = dayBefore,
        message: MailMessage = DateScene.ticket,
        pages: List<MailMessage> = listOf(message),
        dates: MailDates = mailDates("ticket" to DateScene.concert),
        holder: String = "ticket",
        invites: Invites? = null,
    ) {
        val events = DateEvents(dates, calendar)
        val context =
            dateContext(
                pages,
                dates,
                { today },
                toasts = toasts,
                loads = { mail ->
                    flow {
                        loaded += mail.emailId
                        held?.await()
                        val files = if (mail.emailId == holder) attached else emptyList()
                        emit(MessageContent(mail.body, truncated = false, html = null, attachments = files.map(::file)))
                    }
                },
                events = events,
                files = files.read,
                invites = invites,
                launch = { task -> runBlocking { task() } },
            )
        compose.showDated(message, context)
    }

    private fun shows(text: String) = compose.waitForNode(hasText(text))

    private fun absent(text: String) {
        compose.waitForIdle()
        compose.onAllNodesWithText(text).fetchSemanticsNodes().let { assertEquals(text, 0, it.size) }
    }

    @Test
    fun theDayBeforeAnEventTheLineOpensItsOnePdf() {
        open()
        shows(OPEN)
        absent(ADD)

        compose.tapExpectingToast(OPEN, "Opened ticket.pdf", toasts)

        assertViewed("ticket" to "ticket.pdf")
    }

    @Test
    fun onTheDayItselfTheTicketIsStillThere() {
        open(today = LocalDate(2027, 3, 12))

        shows(OPEN)
        shows("Today")
    }

    @Test
    fun aDateOfTheMailsFileHasItsTicketWhenNoCardComes() {
        open(
            attached = listOf("invite.ics", "ticket.pdf"),
            today = LocalDate(2027, 3, 12),
            dates = mailDates("ticket" to DateScene.concert.copy(booking = "ics:t-1", uid = "t-1")),
            invites = HeldInvites(CompletableDeferred<Invite?>(value = null)),
        )

        shows(OPEN)
        shows("Today")
    }

    @Test
    fun twoDaysBeforeTheLineStillAddsToTheCalendar() {
        open(today = LocalDate(2027, 3, 10))

        shows(ADD)
        absent(OPEN)
    }

    @Test
    fun twoPdfsAreNoTicket() {
        open(attached = listOf("ticket.pdf", "terms.pdf"))

        shows(ADD)
        absent(OPEN)
    }

    @Test
    fun aPictureBesideThePdfDoesNotCount() {
        open(attached = listOf("seats.png", "ticket.pdf"))

        compose.tapExpectingToast(OPEN, "Opened ticket.pdf", toasts)

        assertViewed("ticket" to "ticket.pdf")
    }

    @Test
    fun aDeadlineHasNoTicket() {
        open(
            attached = listOf("rechnung.pdf"),
            today = LocalDate(2027, 1, 29),
            message = DateScene.bill,
            dates = mailDates("bill" to DateScene.due),
            holder = "bill",
        )

        shows("Today")
        absent(OPEN)
    }

    @Test
    fun aTicketThatDoesNotDownloadSaysSo() {
        files.works = false
        open()

        compose.tapExpectingToast(OPEN, "Couldn't download ticket.pdf", toasts)

        assertEquals(0, files.opened.size)
        compose.onAllNodes(hasContentDescription(OPEN_IN_APP)).assertCountEquals(0)
    }

    @Test
    fun aSavedEventKeepsItsTicketAndSaysWhereItIs() {
        calendar.event = EventState.AtDate
        open()

        shows("In your calendar")
        shows(OPEN)
    }

    @Test
    fun theSheetAddsToTheCalendarWhereTheTicketTookTheLinesButton() {
        open()
        shows(OPEN)

        compose.onNodeWithText("Tomorrow").performClick()

        shows("Remove date")
        shows(ADD)
    }

    @Test
    fun theLineWaitsForTheMailsFilesAndFetchesTheMailOnce() {
        val body = CompletableDeferred<Unit>()
        held = body
        open(message = DateScene.ticket.copy(attributes = MailAttributes(attachments = listOf("ticket.pdf"))))

        shows("Tomorrow")
        absent(ADD)
        absent(OPEN)
        compose.runOnUiThread { body.complete(Unit) }

        shows(OPEN)
        assertEquals(listOf("ticket"), loaded)
    }

    @Test
    fun aPdfThatTheMailDoesNotListIsStillItsTicket() {
        open(message = DateScene.ticket.copy(attributes = MailAttributes(hasAttachment = false)))

        shows(OPEN)
        assertEquals(listOf("ticket"), loaded)
    }

    @Test
    fun theTicketOfAnOlderMailOpensFromTheNewestPage() {
        val dates = mailDates("invoiced" to DateScene.concert)
        open(message = DateScene.threadRow, pages = DateScene.thread, dates = dates, holder = "invoiced")

        compose.tapExpectingToast(OPEN, "Opened ticket.pdf", toasts)

        assertViewed("invoiced" to "ticket.pdf")
        assertEquals(1, loaded.count { it == "invoiced" })
    }

    /** The viewer shows [file] of its mail, and no other app opened it. */
    private fun assertViewed(file: Pair<String, String>) {
        compose.waitForNode(hasContentDescription(OPEN_IN_APP))
        compose.waitFor { files.viewed == listOf(file) }
        assertEquals(emptyList<Pair<String, String>>(), files.opened)
    }

    private fun file(name: String) =
        MailAttachment(name, if (name.endsWith(".pdf")) "application/pdf" else "image/png", 120_000, name)

    private companion object {
        const val OPEN = "Open ticket"
        const val ADD = "Add to calendar"
    }
}
