package com.otusfoss.mail

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.messages.domain.FiledEmail
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** A conversation's date in a mail the device can make no page of, as an archived one offline. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DatePagelessTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val toasts = ToastState()
    private val dates = mailDates("invoiced" to DateScene.due)
    private val tap =
        isShown() and
            SemanticsMatcher(
                "shows the date",
            ) { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Show the date" }
    private val remove = hasText("Remove date") and hasClickAction()
    private val change = hasText("Change date") and hasClickAction()
    private val undo = hasText("Undo") and hasClickAction()

    /** The pages of the folder's mails; the invoice is archived, so the list saved no page of it. */
    private fun open() {
        val (pages, archived) = DateScene.thread.partition { it.emailId != "invoiced" }
        val conversation = DateScene.threadRow.conversation
        val listed = conversation?.members.orEmpty().filter { it.emailId != "invoiced" }
        val emails = pages.map { it.filedIn("in") } + archived.map { it.filedIn("ar") }
        val row = DateScene.threadRow.copy(conversation = conversation?.copy(members = listed, emails = emails))
        compose.showDated(row, dateContext(pages, dates, toasts = toasts, complete = false))
    }

    private fun MailMessage.filedIn(mailbox: String) = FiledEmail(emailId, setOf(mailbox), arrived)

    private fun shows(text: String) = compose.waitForNode(hasText(text, substring = true))

    private fun click(matcher: SemanticsMatcher) {
        compose.waitForNode(matcher)
        compose.onNode(matcher).performClick()
        compose.waitForIdle()
    }

    /** Lets the sheet, the line and the toast finish moving, without running the toast out. */
    private fun pass() {
        compose.mainClock.advanceTimeBy(SETTLED_MILLIS)
        compose.waitForIdle()
    }

    private fun kept() = dates[MessageKey("acc", "invoiced")]

    @Test
    fun itsDateShowsAndOpensTheSheetWithBothActions() {
        open()
        shows("Due Fri 29 Jan")

        click(tap)

        shows("“Zahlbar bis 29. Januar 2027”")
        compose.waitForNode(change)
        compose.waitForNode(remove)
    }

    @Test
    fun itsDateCanBeRemovedAndPutBack() {
        open()
        click(tap)
        compose.waitForNode(remove)
        compose.mainClock.autoAdvance = false

        compose.onNode(remove).performClick()
        pass()

        assertEquals(emptyList<MailDate>(), kept())
        compose.waitForNoNode(hasText("Due Fri 29 Jan"))
        compose.onNode(undo).performClick()
        pass()
        assertEquals(listOf(DateScene.due), kept())
        shows("Due Fri 29 Jan")
    }

    private companion object {
        const val SETTLED_MILLIS = 1_000L
    }
}
