package com.otusfoss.mail

import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.core.tracking.domain.Shipment
import com.otusfoss.mail.core.tracking.domain.previewShipment
import com.otusfoss.mail.feature.inbox.presentation.components.ReadView
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShipmentConversationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val base = ReadViewFixtures.digest
    private val number = "12345.0012345678"
    private val older =
        base.copy(
            id = "old",
            emailId = "old",
            conversation = null,
            sender = MailSender("Galaxus", "orders@galaxus.ch", brandDomain = "galaxus.ch"),
            location = base.location.copy(mailboxRole = MailboxRole.Inbox, mailboxIds = setOf("in")),
            subject = "Your order has shipped",
            received =
                ControlPanelFixtures.messages
                    .first()
                    .received
                    .copy(time = "08:00"),
            body =
                "Your package is on its way.\n\nExpected delivery: Thursday, 10 December 2026.\n\n" +
                    "Planzer tracking: $number.",
            preview = "Your package is on its way. Planzer tracking: $number.",
        )
    private val latest =
        older.copy(
            id = "new",
            emailId = "new",
            sender = MailSender("Planzer Paket", "no-reply@planzergroup.com", brandDomain = "planzergroup.com"),
            subject = "Ihr Paket ist in Zustellung",
            received = older.received.copy(time = "12:15"),
            preview = "Grüezi Alex, wir bringen Ihr Paket heute.",
            body =
                "Grüezi Alex\n\nZustelltag: Donnerstag, 10. Dezember 2026, 14:00–16:00 Uhr\n\n" +
                    "Sendungsnummer: $number.",
        )

    private fun content(message: MailMessage) =
        MessageContent(
            message.body,
            truncated = false,
            html = null,
            shipment = message.copy(preview = message.body).previewShipment(),
        )

    @Test
    fun cachedCarrierUpdateJoinsTheShopEmailAndSwipesBackToIt() {
        val saved = MutableStateFlow<Shipment?>(null)
        val read =
            ReadViewFixtures.read(emptyList()) {
                loadContent = { flowOf(content(it)) }
            }
        val context =
            inboxContext {
                rowLook =
                    rowLook.copy(cachedShipment = { message ->
                        if (message.id == latest.id) saved else flowOf(content(message).shipment)
                    })
                readView =
                    ReadView { opened ->
                        MessageScreen(opened.message, ReadViewFixtures.actions(), null, read, setOf("in"), opened.close)
                    }
            }
        compose.show {
            CompositionLocalProvider(
                LocalToday provides PinnedToday,
                LocalDateFormatter provides DateFormatter(DateFormatPreference.DayMonthYearDots),
            ) {
                OtusTheme {
                    ProvideTextStyle(panelTextStyle()) {
                        InboxScreen(listOf(latest, older) + ControlPanelFixtures.messages, context = context)
                    }
                }
            }
        }
        compose.withStatusBar()
        compose.onNodeWithText(older.subject).assertIsDisplayed()
        saved.value = content(latest).shipment
        compose.onNodeWithText(older.subject).assertDoesNotExist()
        compose.onNodeWithText("Track").assertIsDisplayed()
        compose.screenshot("inbox/shipment_group")
        compose.onNodeWithText(latest.subject).performClick()
        compose.onNodeWithText("Expected Thu, 10 Dec · 14:00–16:00").assertIsDisplayed()
        compose.screenshot("read/shipment_window")
        compose.onNodeWithText("Grüezi Alex", substring = true).performTouchInput { swipeLeft() }
        compose.onNodeWithText("Expected Thu, 10 Dec").assertIsDisplayed()
        compose.onNodeWithText(older.subject).assertIsDisplayed()
        compose.screenshot("read/shipment_date")
    }
}
