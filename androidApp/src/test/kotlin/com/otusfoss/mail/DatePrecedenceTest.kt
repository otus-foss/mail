package com.otusfoss.mail

import android.webkit.WebView
import androidx.compose.material.ProvideTextStyle
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.messages.domain.MORNING
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.MessageHtml
import com.otusfoss.mail.core.tracking.domain.previewShipment
import com.otusfoss.mail.feature.read.domain.Invite
import com.otusfoss.mail.feature.read.domain.Invites
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What shows instead of the date strip, and what a date that comes late costs the page under it. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [CountingWebView::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DatePrecedenceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val bill = DateScene.bill

    private fun shows(text: String) = compose.waitForNode(hasText(text, substring = true))

    private fun assertNoDateStrip() {
        compose.waitForIdle()
        compose.onAllNodes(hasText("Due Fri", substring = true)).fetchSemanticsNodes().let { assertEquals(0, it.size) }
    }

    @Test
    fun aOneTimeCodeTakesTheDatesPlace() {
        val context =
            dateContext(listOf(bill), mailDates("bill" to DateScene.due)) {
                MessageContent(it.body, truncated = false, html = null, signInCode = SignInCode("123456"))
            }
        compose.showDated(bill, context)
        shows("123 456")
        assertNoDateStrip()
    }

    @Test
    fun aDateUnderAnotherStripStillBringsTheDayBefore() {
        val reminding = ScreenReminders()
        val context =
            dateContext(listOf(bill), mailDates("bill" to DateScene.due)) {
                MessageContent(it.body, truncated = false, html = null, signInCode = SignInCode("123456"))
            }
        compose.showDated(bill, context, actions = reminding.actions)
        shows("123 456")
        assertNoDateStrip()

        compose.onNode(hasContentDescription("More actions") and hasClickAction()).performClick()
        compose
            .onAllNodesWithText("Remind me")
            .onLast()
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        assertEquals(LocalDate(2027, 1, 28).atTime(MORNING), reminding.lead?.at)
    }

    @Test
    fun aParcelTakesTheDatesPlace() {
        // Only a carrier the app knows gives a parcel strip, so this one borrows the parcel tests' mail.
        val parcel =
            bill.copy(
                sender = MailSender("Die Schweizerische Post", "pakete@post.ch", brandDomain = "post.ch"),
                subject = "Ihr Paket ist in Zustellung",
                preview = "Sendungsnummer: 99.35.123456.12345678. Ihre Post",
                location = ReadViewFixtures.digest.location,
            )
        val context =
            dateContext(listOf(parcel), mailDates("bill" to DateScene.due)) {
                MessageContent(it.body, truncated = false, html = null, shipment = it.previewShipment())
            }
        compose.showDated(parcel, context)
        shows("993512345612345678")
        assertNoDateStrip()
    }

    @Test
    fun anInviteTakesTheDatesPlace() {
        val mail = InviteFixtures.mail
        val read = InviteFixtures.read(FakeInvites(InviteFixtures.invite), CoroutineScope(Dispatchers.Main))
        val context = read.withDates(mailDates(mail.emailId to DateScene.due))
        compose.show {
            OtusTheme {
                ProvideTextStyle(panelTextStyle()) {
                    MessageScreen(mail, ReadViewFixtures.actions(), null, context, setOf("in"), onClose = {})
                }
            }
        }
        shows("Accept")
        assertNoDateStrip()
    }

    private val filed = DateScene.concert.copy(booking = "ics:t-1", uid = "t-1")

    /** The invitation's mail, whose calendar file also gave the concert's date, with [invites]. */
    private fun openFiled(invites: Invites) {
        val mail = InviteFixtures.mail
        val read = InviteFixtures.read(invites, CoroutineScope(Dispatchers.Main))
        compose.showDated(mail, read.withDates(mailDates(mail.emailId to filed)))
    }

    private fun assertNoConcertStrip() {
        compose.waitForIdle()
        compose.onAllNodes(hasText("Fri 12 Mar", substring = true)).assertCountEquals(0)
    }

    @Test
    fun aDateOfTheMailsCalendarFileWaitsForItsCardAndShowsOnceNoneComes() {
        val answer = CompletableDeferred<Invite?>()
        openFiled(HeldInvites(answer))
        shows("print?")
        assertNoConcertStrip()

        compose.runOnUiThread { answer.complete(null) }

        shows("Fri 12 Mar")
    }

    @Test
    fun aDateOfTheMailsCalendarFileHasNoStripBesideItsCard() {
        openFiled(FakeInvites(InviteFixtures.invite))

        shows("Accept")

        assertNoConcertStrip()
    }

    /**
     * An HTML page lays out again for every new room under it, so a date that is read after the page
     * showed loads it once more, not once per frame of the strip's way in.
     */
    @Test
    fun aDateReadLaterLoadsAnHtmlPageOnceMore() {
        val dates = mailDates()
        val context =
            dateContext(listOf(bill), dates) {
                MessageContent(it.body, truncated = false, html = MessageHtml(PAGE, remoteContent = false))
            }
        CountingWebView.loads.clear()
        compose.showDated(bill, context)
        compose.waitFor { pageLoads() > 0 }
        compose.settlePages()
        val before = pageLoads()

        compose.runOnUiThread { dates.keep("bill", DateScene.due) }
        shows("Due Fri 29 Jan")
        compose.settlePages()

        assertEquals(before + 1, pageLoads())
    }

    private fun pageLoads() = CountingWebView.loads.count { "Rechnung" in it }

    private companion object {
        const val PAGE = "<p>Guten Tag</p><p>Ihre Rechnung.</p>"
    }
}
