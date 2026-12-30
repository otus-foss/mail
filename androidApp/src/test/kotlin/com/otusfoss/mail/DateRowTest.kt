package com.otusfoss.mail

import androidx.compose.foundation.layout.Column
import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.shared.rows.components.RowSelection
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.codes.presentation.CodeEnds
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.presentation.DateEvents
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.RowFolder
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.messages.presentation.MailClock
import com.otusfoss.mail.core.messages.presentation.components.LocalMailClock
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.presentation.RowDates
import com.otusfoss.mail.feature.inbox.presentation.RowLook
import com.otusfoss.mail.feature.inbox.presentation.components.ConversationRow
import com.otusfoss.mail.feature.inbox.presentation.conversationRow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** A list row's date pill: its words, when it goes, what takes its place, and its tap. */
@RunWith(RobolectricTestRunner::class)
class DateRowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private var time = Instant.parse("2027-01-27T09:00:00Z")
    private val clock = MailClock({ time }, { TimeZone.UTC })
    private val opened = mutableListOf<DatedMail>()
    private var taps = 0

    /** When the row last shown says its mail came. */
    private var arrival = ""

    private val bill =
        DateScene.bill.copy(
            attributes = MailAttributes(unread = true, hasAttachment = true),
            labels = listOf(RowFolder("cl", "Clients", color = "Blue")),
            arrived = Instant.parse("2027-01-23T09:14:00Z"),
        )

    private fun show(
        message: MailMessage = bill,
        date: MailDate = DateScene.due,
        dates: MailDates = mailDates("bill" to date),
        role: MailboxRole = MailboxRole.Inbox,
        selection: RowSelection? = null,
    ) {
        clock.read()
        val folders = mapOf("in" to MessageFolder("in", listOf(role.title), role))
        val look =
            RowLook(
                codeEnds = CodeEnds({ true }) { 10.minutes },
                dates = RowDates(DateEvents(dates), ToastState(), mapOf("acc" to folders)),
            )
        val formatter = DateFormatter(DateFormatPreference.DayMonthYearDots, "en_US")
        val model = conversationRow(message, look, formatter, clock.today, mixed = false)
        arrival = model.text.trailing
        compose.show {
            CompositionLocalProvider(LocalMailClock provides clock, LocalDateFormatter provides formatter) {
                OtusTheme(palette(ThemeBase.Otus)) {
                    ProvideTextStyle(panelTextStyle()) {
                        Column {
                            ConversationRow(
                                message,
                                model,
                                Modifier.testTag(ROW),
                                selection = selection,
                                onDate = { opened += it },
                            ) { taps++ }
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

    private fun row() = compose.onNodeWithTag(ROW).fetchSemanticsNode()

    private fun spoken() = row().config[SemanticsProperties.ContentDescription].first()

    @Test
    fun theWordsCountDownAndThePillGoesOnceTheDayIsOver() {
        show()
        compose.onNodeWithText("Due 29 Jan").assertIsDisplayed()
        val height = row().size.height

        tick("2027-01-28T00:00:00Z")
        compose.onNodeWithText("Due tomorrow").assertIsDisplayed()
        assertTrue(spoken(), "Due tomorrow" in spoken() && "Attachment" in spoken())

        tick("2027-01-29T00:00:00Z")
        compose.onNodeWithText("Due today").assertIsDisplayed()

        tick("2027-01-30T00:00:00Z")
        compose.onNodeWithText("Due today").assertDoesNotExist()
        assertEquals(height, row().size.height)
        assertTrue(spoken(), "Due" !in spoken())
    }

    @Test
    fun anEventIsNamedByItsDayAlone() {
        show(date = DateScene.concert)

        compose.onNodeWithText("12 Mar").assertIsDisplayed()
        assertTrue(spoken(), spoken().endsWith("Event 12 Mar."))
    }

    @Test
    fun aTicketOnTopSaysWhenItIsInPlaceOfWhenItsMailCame() {
        time = Instant.parse("2027-03-11T09:00:00Z")
        val onTop = RowPlacement(LocalDateTime(2027, 3, 12, 20, 0), upcoming = true, dated = true)
        show(DateScene.ticket.copy(placedBy = onTop), dates = mailDates("ticket" to DateScene.concert))

        compose.onNodeWithText("Tmrw, 20:00").assertIsDisplayed()
        compose.onNodeWithText(arrival).assertDoesNotExist()
        assertTrue(spoken(), spoken().endsWith("Event Tomorrow, 20:00."))
        assertTrue(spoken(), arrival !in spoken())

        tick("2027-03-12T00:00:00Z")
        compose.onNodeWithText("Today, 20:00").assertIsDisplayed()

        tick("2027-03-13T00:00:00Z")
        compose.onNodeWithText(arrival).assertIsDisplayed()
    }

    @Test
    fun aTapOnThePillAsksForTheSheetAndLeavesTheRow() {
        show()

        compose.onNode(hasContentDescription("Show the date")).performClick()

        assertEquals(listOf(DatedMail(MessageKey("acc", "bill"), DateScene.due)), opened)
        assertEquals(0, taps)
    }

    @Test
    fun whileTheListSelectsThePillSelectsAsTheRowDoes() {
        show(selection = RowSelection(selected = false))

        compose.onNodeWithText("Due 29 Jan").performClick()

        assertEquals(emptyList<DatedMail>(), opened)
        assertEquals(1, taps)
    }

    @Test
    fun aCorrectionShowsAtOnceAndARemovalTakesThePill() {
        val dates = mailDates("bill" to DateScene.due)
        show(dates = dates)
        val mail = MessageKey("acc", "bill")

        compose.runOnIdle { dates.change(mail, DateScene.due, DateScene.due.copy(day = LocalDate(2027, 1, 28))) }
        compose.onNodeWithText("Due tomorrow").assertIsDisplayed()

        compose.runOnIdle { dates.remove(mail) }
        compose.onNodeWithText("Due tomorrow").assertDoesNotExist()
    }

    @Test
    fun aCodeTakesThePillsPlaceAndGivesItBack() {
        time = Instant.parse("2027-01-23T09:15:00Z")
        show(bill.copy(subject = "Your sign-in code", preview = "Your sign-in code is 482 913."))
        compose.onNodeWithText("Due 29 Jan").assertDoesNotExist()

        tick("2027-01-23T09:30:00Z")

        compose.onNodeWithText("Due 29 Jan").assertIsDisplayed()
    }

    @Test
    fun aRowOfSpamNamesNoDate() {
        show(role = MailboxRole.Junk)

        compose.onNodeWithText("Due 29 Jan").assertDoesNotExist()
    }

    private companion object {
        const val ROW = "row"
    }
}
