package com.otusfoss.mail

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.messages.presentation.components.ReadyTime
import com.otusfoss.mail.core.reminders.presentation.components.ReminderSheet
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Remind me sheet with The day before, the extra time a mail with a deadline brings. */
@RunWith(RobolectricTestRunner::class)
class DayBeforeSheetTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val sunday = LocalDateTime(2027, 1, 24, 10, 0)
    private val thursday = LocalDateTime(2027, 1, 28, 8, 0)
    private var reminded: LocalDateTime? = null

    @Test
    fun aDayBeforeThatIsAheadLeadsTheSheet() {
        show(sunday, thursday)

        shows("Thu 28 Jan, 8:00")
        assertTrue(top(DAY_BEFORE) < top("This evening"))
        compose.onNodeWithText(DAY_BEFORE).performClick()
        compose.waitForIdle()

        assertEquals(thursday, reminded)
    }

    @Test
    fun aDayBeforeThatHasPassedIsLeftOut() {
        show(sunday, LocalDateTime(2027, 1, 24, 8, 0))

        shows("Tomorrow morning")
        absent(DAY_BEFORE)
    }

    @Test
    fun itStandsForTomorrowMorningWhenTheyAreTheSameMoment() {
        show(sunday, LocalDateTime(2027, 1, 25, 8, 0))

        shows(DAY_BEFORE)
        shows("Mon, 8:00")
        absent("Tomorrow morning")
        shows("This evening")
    }

    @Test
    fun onAFridayItStandsForMondayMorningForADateOnTheTuesday() {
        show(LocalDateTime(2027, 1, 29, 10, 0), LocalDateTime(2027, 2, 1, 8, 0))

        shows("Mon 1 Feb, 8:00")
        shows("Tomorrow morning")
        absent("Monday morning")
    }

    @Test
    fun onAFridayADateOnTheMondayBringsItsSunday() {
        show(LocalDateTime(2027, 1, 29, 10, 0), LocalDateTime(2027, 1, 31, 8, 0))

        shows("Sun 31 Jan, 8:00")
        shows("Tomorrow morning")
        shows("Monday morning")
    }

    @Test
    fun aDayBeforeInTheNewYearNeedsNoYearWhenItIsNear() {
        show(LocalDateTime(2027, 12, 27, 10, 0), LocalDateTime(2028, 1, 3, 8, 0))

        shows("Mon 3 Jan, 8:00")
    }

    @Test
    fun aDayBeforeInAnotherYearFarAheadSaysItsYear() {
        show(sunday, LocalDateTime(2028, 1, 27, 8, 0))

        shows("Thu 27 Jan 2028, 8:00")
    }

    @Test
    fun theTimeInUseHasTheCheck() {
        show(sunday, thursday, chosen = thursday)

        compose.onNodeWithText(DAY_BEFORE).assertIsSelected()
    }

    private fun show(
        now: LocalDateTime,
        at: LocalDateTime,
        chosen: LocalDateTime? = null,
    ) = compose.show {
        OtusTheme {
            CompositionLocalProvider(LocalDateFormatter provides DateFormatter(DateFormatPreference.DayMonthYearDots)) {
                ReminderSheet(
                    now,
                    chosen,
                    onRemind = { reminded = it },
                    onDismiss = {},
                    first = ReadyTime(DAY_BEFORE, Res.drawable.symbol_event, at),
                )
            }
        }
    }

    private fun top(text: String) = compose.onNodeWithText(text).getBoundsInRoot().top

    private fun shows(text: String) = compose.waitForNode(hasText(text))

    private fun absent(text: String) = compose.waitForNoNode(hasText(text))

    private companion object {
        const val DAY_BEFORE = "The day before"
    }
}
