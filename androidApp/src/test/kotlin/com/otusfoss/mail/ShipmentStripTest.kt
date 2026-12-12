package com.otusfoss.mail

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.core.tracking.domain.previewShipment
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShipmentStripTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private var opened: String? = null
    private val browser =
        object : UriHandler {
            override fun openUri(uri: String) {
                opened = uri
            }
        }
    private val fixtures = ReadViewFixtures
    private val delivery = "Wir stellen Ihnen heute ein Paket von Galaxus zu."
    private val post =
        fixtures.invoice.copy(
            id = "parcel",
            emailId = "parcel",
            sender = MailSender("Die Schweizerische Post", "pakete@post.ch", brandDomain = "post.ch"),
            subject = "Ihr Paket ist in Zustellung",
            preview = "Sendungsnummer: 99.35.123456.12345678. Ihre Post",
            body =
                "Guten Tag Alex\n\n$delivery\n\n" +
                    "Sendungsnummer: 99.35.123456.12345678\n\nFreundliche Grüsse\nIhre Post",
            location = fixtures.digest.location,
        )

    private fun show(
        message: MailMessage,
        theme: ThemeBase,
    ) {
        val context =
            fixtures.read(listOf(message)) {
                loadContent =
                    { flowOf(MessageContent(it.body, truncated = false, html = null, shipment = it.previewShipment())) }
            }
        compose.show {
            CompositionLocalProvider(LocalUriHandler provides browser) {
                OtusTheme(palette(theme)) {
                    ProvideTextStyle(panelTextStyle()) {
                        MessageScreen(message, fixtures.actions(), null, context, setOf("in"), onClose = {})
                    }
                }
            }
        }
        compose.withStatusBar()
    }

    @Test
    fun copyingKeepsTheTrackingButtonAvailable() {
        show(post, ThemeBase.Otus)
        compose.onNodeWithText("Out for delivery").assertIsDisplayed()
        compose.screenshot("read/shipment")
        compose.onNodeWithContentDescription("Copy tracking number").performClick()
        compose.onNodeWithContentDescription("Copied").assertIsDisplayed()
        val clipboard = compose.activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(
            "993512345612345678",
            clipboard.primaryClip!!
                .getItemAt(0)
                .text
                .toString(),
        )
        assertNull(opened)
        compose.screenshot("read/shipment_copied")
        compose.onNodeWithText("Open tracking").performClick()
        assertEquals(post.previewShipment()!!.url, opened)
    }

    @Test
    @Config(qualifiers = "w320dp-h800dp-mdpi")
    fun aNarrowScreenKeepsTheNumberWhenTheStageIsUnknown() {
        show(post.copy(subject = "Ihre Sendungsnummer"), ThemeBase.Light)
        compose.onNodeWithText("993512345612345678").assertIsDisplayed()
        compose.onNodeWithText("Open tracking").assertIsDisplayed()
        compose.onNodeWithText("Out for delivery").assertDoesNotExist()
        compose.screenshot("read/shipment_unknown")
    }

    @Test
    fun theFirstStepOnlyFillsOneDot() {
        val announced =
            post.copy(
                subject = "Sendung elektronisch angekündigt",
                body = post.body.replace(delivery, "Galaxus hat ein Paket angemeldet."),
            )
        show(announced, ThemeBase.Light)
        compose.onNodeWithText("Label created").assertIsDisplayed()
        compose.screenshot("read/shipment_announced")
    }

    @Test
    fun aShipmentFromChinaShowsTransit() {
        val message =
            post.copy(
                sender = MailSender("AliExpress", "orders@aliexpress.com", brandDomain = "aliexpress.com"),
                subject = "Your order has shipped",
                preview = "YunExpress tracking number: YT2621200705470145.",
                body =
                    "Hi Alex,\n\nYour package is on its way to Zürich.\n\n" +
                        "YunExpress tracking number: YT2621200705470145",
            )
        show(message, ThemeBase.Otus)
        compose.onNodeWithText("In transit").assertIsDisplayed()
        compose.screenshot("read/shipment_transit")
    }

    @Test
    fun completedDelivery() {
        val delivered =
            post.copy(
                subject = "Ihr Paket wurde zugestellt",
                body = post.body.replace(delivery, "Ihr Paket ist angekommen."),
            )
        show(delivered, ThemeBase.Black)
        compose.onNodeWithText("Delivered").assertIsDisplayed()
        compose.screenshot("read/shipment_delivered")
    }

    @Test
    fun junkHasNoShortcut() {
        show(post.copy(location = post.location.copy(mailboxIds = setOf("sp"))), ThemeBase.Light)
        compose.onNodeWithText("Open tracking").assertDoesNotExist()
    }

    @Test
    fun inboxOpensTheCarrierWithoutOpeningTheMessage() {
        val junk = post.copy(id = "spam", location = post.location.copy(mailboxRole = MailboxRole.Junk))
        val first = ControlPanelFixtures.messages.first()
        val messages =
            listOf(post.copy(received = first.received.copy(time = "12:15"))) + ControlPanelFixtures.messages + junk
        compose.show {
            CompositionLocalProvider(LocalToday provides PinnedToday, LocalUriHandler provides browser) {
                OtusTheme { InboxScreen(messages, context = inboxContext()) }
            }
        }
        compose.withStatusBar()
        compose.screenshot("inbox/track")
        assertNull(opened)
        compose.onNodeWithText("Track").performClick()
        assertEquals(post.previewShipment()!!.url, opened)
    }
}
