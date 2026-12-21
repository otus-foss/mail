package com.otusfoss.mail

import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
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
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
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
    @Config(qualifiers = "w320dp-h800dp-mdpi")
    fun tappingTheDateOpensTrackingOnNarrowScreens() {
        showDeliveries(ThemeBase.Light)
        compose.screenshot("inbox/track_date_narrow")
        compose.onNodeWithText("Dec 10").performTouchInput { click(percentOffset(0.8f, 0.5f)) }
        compose.waitForIdle()
        assertEquals(listOf("https://quickpac.ch/de/tracking?identcode=440012345612345678"), opened)
        compose.onNodeWithText("Ihr Paket ist unterwegs").performClick()
        compose.onNodeWithText("Dec 10").assertIsDisplayed()
        compose.screenshot("read/shipment_day_month")
    }

    @Test
    fun aDeliveredUpdateDropsTheEstimateAndKeepsTheAction() {
        showDeliveries(ThemeBase.Black)
        compose.screenshot("inbox/track_date_black")
        compose.onNodeWithText("Track").performClick()
        assertEquals(listOf("https://www.evri.com/track/parcel/H044CA0012345678/details"), opened)
    }

    @Test
    fun theDeliveryRangeInReadMatchesTheInbox() {
        showDeliveries(ThemeBase.Otus)
        compose.onNodeWithText("Dec 12–15").performTouchInput { click(percentOffset(0.15f, 0.5f)) }
        compose.waitForIdle()
        assertEquals(listOf("https://www.sypost.net/search?orderNo=SY12345678901"), opened)
        compose.onNodeWithText("Your order has shipped").performClick()
        compose.onNodeWithText("Dec 12–15").assertIsDisplayed()
        compose.screenshot("read/shipment_range")
    }

    private val opened = mutableListOf<String>()
    private val browser =
        object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }

    private fun showDeliveries(theme: ThemeBase) {
        val delivery = "Zustelltag: 10. Dezember. Paketnummer: 44.00.123456.12345678."
        val expected =
            latest.copy(
                sender = MailSender("Quickpac", "mail@quickpac.ch", brandDomain = "quickpac.ch"),
                subject = "Ihr Paket ist unterwegs",
                body = delivery,
                preview = delivery,
            )
        val confirmation = "Tracking ID: H044CA0012345678. Expected delivery: December 9, 2026."
        val delivered =
            older.copy(
                sender = MailSender("Evri", "mail@evri.com", brandDomain = "evri.com"),
                subject = "Your parcel was delivered",
                body = confirmation,
                preview = confirmation,
            )
        val notice = "Expected delivery: Dec 12–15, 2026. SunYou tracking: SY12345678901."
        val range =
            older.copy(
                id = "range",
                emailId = "range",
                sender = MailSender("AliExpress", "orders@aliexpress.com", brandDomain = "aliexpress.com"),
                subject = "Your order has shipped",
                received = latest.received.copy(time = "11:45"),
                body = notice,
                preview = notice,
            )
        val context = inboxContext { readView = shipmentReadView() }
        val messages = listOf(expected, range, delivered) + ControlPanelFixtures.messages
        compose.show {
            CompositionLocalProvider(
                LocalToday provides PinnedToday,
                LocalUriHandler provides browser,
                LocalDateFormatter provides DateFormatter(DateFormatPreference.MonthDayYearSlashes),
            ) {
                OtusTheme(palette(theme)) {
                    ProvideTextStyle(panelTextStyle()) { InboxScreen(messages, context = context) }
                }
            }
        }
        compose.withStatusBar()
        compose
            .onNodeWithText("Dec 10")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("Track package, expected Dec 10")
        compose
            .onNodeWithText("Dec 12–15")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("Track package, expected Dec 12–15")
        compose.onNodeWithText("Track").assertIsDisplayed().assertContentDescriptionEquals("Track package")
        compose.onNodeWithText("Dec 9").assertDoesNotExist()
        assertEquals(emptyList<String>(), opened)
    }

    private fun shipmentReadView(): ReadView {
        val read =
            ReadViewFixtures.read(emptyList()) {
                loadContent = { flowOf(content(it)) }
            }
        return ReadView { page ->
            MessageScreen(page.message, ReadViewFixtures.actions(), null, read, setOf("in"), page.close)
        }
    }

    @Test
    fun aCachedEstimateReplacesTrackAndAConflictStaysHiddenAfterMarkingRead() {
        val parcel = older.copy(location = older.location.copy(mailboxRole = MailboxRole.Archive))
        val row = mutableStateOf(parcel)
        val cache = MutableStateFlow(parcel.previewShipment())
        var subscriptions = 0
        val context =
            inboxContext {
                rowLook =
                    rowLook.copy(cachedShipment = {
                        subscriptions++
                        cache
                    })
            }
        compose.show {
            CompositionLocalProvider(
                LocalToday provides PinnedToday,
                LocalDateFormatter provides DateFormatter(DateFormatPreference.DayMonthYearDots),
            ) {
                OtusTheme { InboxScreen(listOf(row.value), context = context) }
            }
        }
        compose.onNodeWithText("Track").assertIsDisplayed()
        cache.value = content(parcel).shipment
        compose.onNodeWithText("Track").assertDoesNotExist()
        compose
            .onNodeWithText("10 Dec")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("Track package, expected 10 Dec")
        cache.value = null
        compose.onNodeWithText("10 Dec").assertDoesNotExist()
        row.value = parcel.copy(attributes = parcel.attributes.copy(unread = !parcel.attributes.unread))
        compose.onNodeWithText("10 Dec").assertDoesNotExist()
        compose.onNodeWithText("Track").assertDoesNotExist()
        assertEquals(1, subscriptions)
    }

    @Test
    fun cachedCarrierUpdateJoinsTheShopEmailAndSwipesBackToIt() {
        val saved = MutableStateFlow<Shipment?>(null)
        val context =
            inboxContext {
                rowLook =
                    rowLook.copy(cachedShipment = { message ->
                        if (message.id == latest.id) saved else flowOf(content(message).shipment)
                    })
                readView = shipmentReadView()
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
        compose.onNodeWithText("10 Dec").assertIsDisplayed()
        compose.screenshot("inbox/shipment_group")
        compose.onNodeWithText(latest.subject).performClick()
        compose.onNodeWithText("Thu 10 Dec · 14:00–16:00").assertIsDisplayed()
        compose.screenshot("read/shipment_window")
        compose.onNodeWithText("Grüezi Alex", substring = true).performTouchInput { swipeLeft() }
        // The card keeps the newest update while the older shop email is on screen.
        compose.onNodeWithText("Thu 10 Dec · 14:00–16:00").assertIsDisplayed()
        compose.onAllNodesWithText(older.subject).onFirst().assertIsDisplayed()
        compose.screenshot("read/shipment_date")
    }
}
