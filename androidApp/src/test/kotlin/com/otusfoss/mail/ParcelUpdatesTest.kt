package com.otusfoss.mail

import androidx.compose.material.ProvideTextStyle
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.messages.domain.MailConversation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.ThreadEmail
import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.core.tracking.domain.previewShipment
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** A parcel whose three Post mails the Inbox grouped into one row, read in the Read view. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ParcelUpdatesTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val fixtures = ReadViewFixtures
    private val number = "Sendungsnummer: 99.35.123456.12345678"

    private fun update(
        id: String,
        subject: String,
        date: String,
    ) = fixtures.invoice.copy(
        id = id,
        emailId = id,
        sender = MailSender("Die Schweizerische Post", "pakete@post.ch", brandDomain = "post.ch"),
        subject = subject,
        preview = "$number. Ihre Post",
        body = "Guten Tag Alex\n\n$number\n\nIhre Post",
        received = ReceivedAt(date, "08:00"),
        location = fixtures.digest.location,
    )

    private val updates =
        listOf(
            update("out", "Ihr Paket ist in Zustellung", "2026-10-18"),
            update("way", "Ihre Sendung ist unterwegs", "2026-10-16"),
            update("label", "Sendung elektronisch angekündigt", "2026-10-15"),
        )

    private val row =
        updates.first().copy(
            conversation =
                MailConversation(
                    "parcel",
                    updates.size,
                    ThreadEmail(updates.first().sender, emptyList(), updates.first().received),
                    listOf(updates.first().sender),
                    answered = false,
                    members = updates.map { ThreadMember(it.emailId, it.location.mailboxIds, "in") },
                    shipmentPages = updates,
                ),
        )

    private fun show(message: MailMessage) {
        val context =
            fixtures.read(updates) {
                loadContent =
                    { flowOf(MessageContent(it.body, truncated = false, html = null, shipment = it.previewShipment())) }
            }
        compose.show {
            OtusTheme {
                ProvideTextStyle(panelTextStyle()) {
                    MessageScreen(message, fixtures.actions(), null, context, setOf("in"), onClose = {})
                }
            }
        }
        compose.withStatusBar()
    }

    @Test
    fun theOpenLineListsEarlierUpdatesUnderTheNewest() {
        show(row)
        compose.shown("In transit").assertDoesNotExist()
        compose.shown("Out for delivery").performClick()
        compose.shown("In transit").assertIsDisplayed()
        compose.shown("Label created").assertIsDisplayed()
        compose.screenshot("read/parcel_updates")
    }

    @Test
    fun tappingAnUpdateTurnsToItsMailAndKeepsTheNewestStatus() {
        show(row)
        compose.shown("Out for delivery").performClick()
        compose.shown("In transit").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Ihre Sendung ist unterwegs").assertIsDisplayed()
        compose.shown("Out for delivery").assertIsDisplayed()
        compose
            .onNode(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true) and isShown())
            .assert(SemanticsMatcher("names In transit") { it.config.toString().contains("In transit") })
        compose.screenshot("read/parcel_updates_earlier")
    }
}
