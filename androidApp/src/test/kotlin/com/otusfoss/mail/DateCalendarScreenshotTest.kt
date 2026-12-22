package com.otusfoss.mail

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.core.dates.presentation.DateEvents
import com.otusfoss.mail.core.messages.domain.MailMessage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The strip, the date sheet and the event sheet as a date goes into the calendar, in each theme. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DateCalendarScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun aTicketInOtus() = ticket(ThemeBase.Otus, "otus")

    @Test
    fun aTicketInLight() = ticket(ThemeBase.Light, "light")

    @Test
    fun aTicketInBlack() = ticket(ThemeBase.Black, "black")

    @Test
    fun aBillInOtus() = bill(ThemeBase.Otus, "otus")

    @Test
    fun aBillInLight() = bill(ThemeBase.Light, "light")

    @Test
    fun aBillInBlack() = bill(ThemeBase.Black, "black")

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi")
    fun aTicketAtTwiceTheTextSizeOnASmallScreen() = ticket(ThemeBase.Otus, "large", fontScale = 2f)

    /** The strip with its button, the event sheet, the saved strip and the saved date's sheet. */
    private fun ticket(
        theme: ThemeBase,
        name: String,
        fontScale: Float = 1f,
    ) {
        show(DateScene.ticket, theme, fontScale)
        shot("Add to calendar", "${name}_ticket_strip")
        tap("Add to calendar")
        shot("Save", "${name}_ticket_event")
        tap("Save")
        shot("In your calendar", "${name}_ticket_saved_strip")
        tap("Fri 12 Mar, 20:00")
        shot("Remove from calendar", "${name}_ticket_saved_sheet")
    }

    /** The deadline's sheet with its row, and the event sheet of a whole day. */
    private fun bill(
        theme: ThemeBase,
        name: String,
    ) {
        show(DateScene.bill, theme)
        tap("Due Fri 29 Jan")
        shot("Add to calendar", "${name}_bill_sheet")
        tap("Add to calendar")
        shot("Save", "${name}_bill_event")
    }

    private fun show(
        message: MailMessage,
        theme: ThemeBase,
        fontScale: Float = 1f,
    ) {
        val concert = DateScene.concert.copy(title = "Nachtfalter, live")
        val dates = mailDates("ticket" to concert, "bill" to DateScene.due)
        val context = dateContext(listOf(message), dates, events = DateEvents(dates, ScreenCalendar()))
        compose.showDated(message, context, palette(theme), fontScale)
    }

    private fun tap(text: String) {
        compose.waitForNode(hasText(text))
        compose.onNodeWithText(text).performClick()
    }

    private fun shot(
        shows: String,
        name: String,
    ) {
        compose.waitForNode(hasText(shows))
        compose.screenshot("read/calendar_$name")
    }
}
