package com.otusfoss.mail

import androidx.compose.foundation.layout.Column
import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.rows.components.RowSelection
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.codes.presentation.CodeEnds
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.RowFolder
import com.otusfoss.mail.core.messages.presentation.MailClock
import com.otusfoss.mail.core.messages.presentation.components.LocalMailClock
import com.otusfoss.mail.feature.inbox.presentation.RowLook
import com.otusfoss.mail.feature.inbox.presentation.components.ConversationRow
import com.otusfoss.mail.feature.inbox.presentation.conversationRow
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** A list row's copy pill, from the arrival of a code to past its end. */
@RunWith(RobolectricTestRunner::class)
class CodeRowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private var time = Instant.parse("2026-12-22T14:25:00Z")
    private var zone: TimeZone = TimeZone.UTC
    private val clock = MailClock({ time }, { zone })
    private var findDates by mutableStateOf(true)
    private var recorded by mutableStateOf<Duration?>(10.minutes)
    private var direction = LayoutDirection.Ltr

    private val mail =
        ReadViewFixtures.digest.copy(
            id = "code",
            emailId = "code",
            sender = MailSender("Birken Bank", "noreply@birkenbank.example"),
            subject = "Your sign-in code",
            preview = "Your sign-in code is 482 913.",
            received = ReceivedAt("2026-12-22", "14:22"),
            arrived = Instant.parse("2026-12-22T14:22:00Z"),
            attributes = MailAttributes(unread = true, hasAttachment = true, flagged = true),
            labels = listOf(RowFolder("cl", "Clients", color = "Blue")),
        )

    /** The row of [message], and under it the row the same mail would have without a code. */
    private fun show(
        message: MailMessage = mail,
        selection: RowSelection? = null,
        onClick: () -> Unit = {},
    ) {
        clock.read()
        val look = RowLook(codeEnds = CodeEnds({ findDates }) { recorded })
        val formatter = DateFormatter(DateFormatPreference.DayMonthYearDots, "en_US")
        val model = conversationRow(message, look, formatter, clock.today, mixed = false)
        compose.show {
            CompositionLocalProvider(LocalMailClock provides clock, LocalLayoutDirection provides direction) {
                OtusTheme(palette(ThemeBase.Otus)) {
                    ProvideTextStyle(panelTextStyle()) {
                        Column {
                            ConversationRow(message, model, Modifier.testTag(ROW), selection, onClick = onClick)
                            ConversationRow(message, model.copy(code = null), Modifier.testTag(PLAIN)) {}
                        }
                    }
                }
            }
        }
    }

    private fun tick(to: String) {
        compose.runOnIdle {
            time = Instant.parse(to)
            clock.read()
        }
        compose.waitForIdle()
    }

    private fun height(tag: String) =
        compose
            .onNodeWithTag(tag)
            .fetchSemanticsNode()
            .size.height

    private fun picture(tag: String) =
        compose
            .onNodeWithTag(tag)
            .captureToImage()
            .asAndroidBitmap()

    private fun spoken(tag: String) =
        compose
            .onNodeWithTag(tag)
            .fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription]
            .first()

    private fun pill() = compose.onNodeWithText(SHOWN_CODE)

    private fun assertPill(shown: Boolean) = pill().run { if (shown) assertIsDisplayed() else assertDoesNotExist() }

    @Test
    fun thePillGoesAtTheEndAndTheRowShowsWhatItShowsForOtherMail() {
        show()
        assertPill(shown = true)
        val height = height(ROW)
        assertEquals(height(PLAIN), height)
        assertFalse(picture(PLAIN).sameAs(picture(ROW)))
        val spoken = spoken(ROW)

        tick("2026-12-22T14:32:00Z")
        assertPill(shown = true)

        tick("2026-12-22T14:33:00Z")
        assertPill(shown = false)
        assertEquals(height, height(ROW))
        assertTrue("The ended row looks like any other", picture(PLAIN).sameAs(picture(ROW)))
        assertEquals(spoken, spoken(ROW))
        assertTrue(spoken, "Attachment" in spoken && "Flagged" in spoken && "Folders: Clients" in spoken)
    }

    @Test
    fun aCodeFromTheFirstHalfPastTwoOfTheAutumnNightLosesItsPillTenMinutesLater() {
        // Zurich's clocks go back from 3:00 to 2:00 on 31 October 2027, so 2:30 happens twice.
        zone = TimeZone.of("Europe/Zurich")
        time = Instant.parse("2027-10-31T00:35:00Z")
        show(
            mail.copy(
                received = ReceivedAt("2027-10-31", "02:30"),
                arrived = Instant.parse("2027-10-31T00:30:00Z"),
            ),
        )
        assertPill(shown = true)

        tick("2027-10-31T00:41:00Z")
        assertPill(shown = false)
    }

    @Test
    fun copiedShowsItsTwoSecondsAlsoWhenTheCodeEndsMeanwhile() {
        show()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        pill().performClick()
        compose.mainClock.advanceTimeBy(500)
        time = Instant.parse("2026-12-22T14:33:00Z")
        compose.runOnUiThread { clock.read() }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Copied").assertIsDisplayed()

        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithText("Copied").assertDoesNotExist()
        assertPill(shown = false)
    }

    @Test
    fun whileSelectingATapOnThePillSelectsTheRowInsteadOfCopying() {
        var taps = 0
        show(selection = RowSelection(selected = false)) { taps++ }

        pill().performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Copied").assertDoesNotExist()
        assertEquals(1, taps)
    }

    @Test
    fun aLifetimeReadAfterTheRowShowsEndsThePill() {
        recorded = null
        time = Instant.parse("2026-12-22T14:40:00Z")
        show()
        assertPill(shown = true)

        recorded = 10.minutes
        compose.waitForIdle()

        assertPill(shown = false)
    }

    @Test
    fun aCodeThatNamesNoTimeIsOfferedForADay() {
        recorded = null
        time = Instant.parse("2026-12-23T14:21:00Z")
        show()
        assertPill(shown = true)

        tick("2026-12-23T14:22:00Z")

        assertPill(shown = false)
    }

    @Test
    fun noCodeEndsWhileFindDatesInMailIsOff() {
        findDates = false
        time = Instant.parse("2026-12-24T09:00:00Z")
        show()
        assertPill(shown = true)

        findDates = true
        compose.waitForIdle()
        assertPill(shown = false)
    }

    @Test
    fun anEndedCodeDoesNotBringOutTheParcelTheSameMailNames() {
        val parcel =
            mail.copy(
                sender = MailSender("Die Schweizerische Post", "pakete@post.ch", brandDomain = "post.ch"),
                preview = "Your sign-in code is 482 913. Sendungsnummer: 99.35.123456.12345678.",
            )
        time = Instant.parse("2026-12-22T15:00:00Z")

        show(parcel)

        assertPill(shown = false)
        compose.onNodeWithText("Track").assertDoesNotExist()
        assertNull(shipment(parcel))
        assertNotNull(shipment(parcel.copy(preview = "Sendungsnummer: 99.35.123456.12345678.")))
    }

    private fun shipment(message: MailMessage) =
        DateFormatter(DateFormatPreference.DayMonthYearDots)
            .let { conversationRow(message, RowLook(), it, clock.today, mixed = false) }
            .shipment

    @Test
    fun aRightToLeftLayoutKeepsThePillsGroupsInOrder() {
        direction = LayoutDirection.Rtl
        show()

        val layouts = mutableListOf<TextLayoutResult>()
        compose
            .onAllNodes(hasText(SHOWN_CODE) and hasAnyAncestor(hasTestTag(ROW)), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .firstNotNullOf { it.config.getOrNull(SemanticsActions.GetTextLayoutResult) }
            .action
            ?.invoke(layouts)
        val first = layouts.single().getBoundingBox(SHOWN_CODE.indexOf('4'))
        val second = layouts.single().getBoundingBox(SHOWN_CODE.indexOf('9'))

        assertTrue("482 must stand left of 913: $first, $second", first.left < second.left)
    }

    private companion object {
        const val ROW = "row"
        const val PLAIN = "plain"
    }
}
