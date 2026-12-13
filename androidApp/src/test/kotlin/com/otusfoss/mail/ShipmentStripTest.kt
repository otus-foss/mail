package com.otusfoss.mail

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.otusfoss.core.designsystem.mail.read.components.ShipmentProgress
import com.otusfoss.core.designsystem.mail.read.components.ShipmentStrip
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.core.tracking.domain.Shipment
import com.otusfoss.mail.core.tracking.domain.previewShipment
import com.otusfoss.mail.feature.inbox.presentation.ShipmentLookup
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import kotlinx.coroutines.flow.MutableStateFlow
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

    private fun copyAction(label: String = "Copy tracking number") =
        compose.onNode(SemanticsMatcher(label) { it.config.getOrNull(SemanticsActions.OnClick)?.label == label })

    private fun assertCopied(number: String) {
        val clipboard = compose.activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copied =
            clipboard.primaryClip!!
                .getItemAt(0)
                .text
                .toString()
        assertEquals(number, copied)
    }

    @Test
    fun onlyTheTrackingButtonOpensTheCarrierAndNoTapReachesTheMail() {
        val taps = mutableListOf<String>()
        compose.show {
            OtusTheme {
                Box {
                    Box(Modifier.fillMaxSize().clickable { taps += "mail" })
                    ShipmentStrip(
                        number = "12345.0012345678",
                        progress = ShipmentProgress("In transit", 2, 4),
                        copy = UiAction("Copy tracking number") { taps += "copy" },
                        track = UiAction("Open tracking") { taps += "track" },
                        modifier = Modifier.testTag("shipment"),
                        estimate = "10 Dec · 14:00–16:00",
                    )
                }
            }
        }
        compose.onNodeWithText("In transit", useUnmergedTree = true).performTouchInput { click() }
        compose.onNodeWithText("10 Dec · 14:00–16:00", useUnmergedTree = true).performTouchInput { click() }
        compose.onNodeWithText("12345.0012345678", useUnmergedTree = true).performTouchInput { click() }
        compose.onNodeWithTag("shipment").performTouchInput {
            click(Offset(width * 0.02f, centerY))
            click(Offset(centerX, height * 0.05f))
            click(center)
        }
        compose.onNodeWithText("Open tracking").performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(List(6) { "copy" } + "track", taps)
    }

    @Test
    fun copyingKeepsTheTrackingButtonAvailable() {
        show(post, ThemeBase.Otus)
        compose.onNodeWithText("Out for delivery").assertIsDisplayed()
        compose.screenshot("read/shipment")
        copyAction().performClick()
        copyAction("Copied").assertIsDisplayed()
        assertCopied("993512345612345678")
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

    private val planzer =
        post.copy(
            sender = MailSender("Planzer Paket", "no-reply@planzergroup.com", brandDomain = "planzergroup.com"),
            subject = "Ihre Sendung ist unterwegs zu Ihnen",
            preview = "Sendungsnummer: 12345.0012345678. Ihre Zustellung",
            body =
                "Grüezi Alex\n\nIhre Sendung ist unterwegs zu Ihnen.\n\n" +
                    "Zustelltag: Donnerstag, 10. Dezember\n\nSendungsnummer: 12345.0012345678",
        )

    @Test
    fun aPlanzerNoticeKeepsItsDottedNumber() {
        show(planzer, ThemeBase.Otus)
        compose.onNodeWithText("In transit").assertIsDisplayed()
        compose.onNodeWithText("12345.0012345678").assertIsDisplayed()
        compose.screenshot("read/shipment_planzer")
        copyAction().performClick()
        assertCopied("12345.0012345678")
        compose.onNodeWithText("Open tracking").performClick()
        assertEquals("https://www.planzer-paket.ch/de/empfangen/", opened)
    }

    @Test
    fun trackingAppearsWhenTheBodyArrivesAfterThePreview() {
        val cache = MutableStateFlow<Shipment?>(null)
        val short = planzer.copy(preview = "Grüezi Alex, Ihre Sendung ist unterwegs zu Ihnen.")
        showInbox(short, trackForwards = false) { row ->
            assertEquals(short.id, row.id)
            cache
        }
        compose.onNodeWithText("Track").assertDoesNotExist()
        cache.value = planzer.previewShipment()
        compose.onNodeWithText("Track").assertIsDisplayed()
        compose.screenshot("inbox/track_cached")
        compose.onNodeWithText("Track").performClick()
        assertEquals(cache.value!!.url, opened)
    }

    @Test
    fun devInboxTracksACheckedNumberFromAPersonalForward() {
        val message =
            post.copy(
                sender = MailSender("Alex", "alex@example.org", brandDomain = "example.org"),
                subject = "Fwd: Your UPS parcel is on the way",
                preview = "UPS tracking: 1Z999AA10123456784. View your delivery",
            )
        showInbox(message, trackForwards = true)
        compose.screenshot("inbox/track_forward")
        compose.onNodeWithText("Track").performClick()
        assertEquals("https://www.ups.com/track?tracknum=1Z999AA10123456784", opened)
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
        showInbox(post, trackForwards = false)
        compose.screenshot("inbox/track")
        assertNull(opened)
        compose.onNodeWithText("Track").performClick()
        assertEquals(post.previewShipment()!!.url, opened)
    }

    private fun showInbox(
        message: MailMessage,
        trackForwards: Boolean,
        cachedShipment: ShipmentLookup? = null,
    ) {
        val junk = message.copy(id = "spam", location = message.location.copy(mailboxRole = MailboxRole.Junk))
        val first = ControlPanelFixtures.messages.first()
        val latest = message.copy(received = first.received.copy(time = "12:15"))
        val messages = listOf(latest) + ControlPanelFixtures.messages + junk
        val context =
            inboxContext {
                rowLook =
                    rowLook.copy(trackForwards = trackForwards, cachedShipment = cachedShipment)
            }
        compose.show {
            CompositionLocalProvider(LocalToday provides PinnedToday, LocalUriHandler provides browser) {
                OtusTheme { InboxScreen(messages, context = context) }
            }
        }
        compose.withStatusBar()
    }
}
