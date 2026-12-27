package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class CalendarDoubleTapTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun useIsoDateDisplay() {
        compose.runOnUiThread { compose.activity.showIsoDateApp() }
    }

    @Test
    fun doubleTapReplacesExistingRangeWithDateThroughToday() {
        compose.openDateRange()
        compose.onNodeWithText("Last 30 days").performClick()
        val today = LocalDate.now()
        // On the 7th and the 30th, the 1st starts the "This week" or "This month" preset instead of a range.
        val date = today.withDayOfMonth(if (today.dayOfMonth in setOf(7, 30)) 2 else 1)
        compose
            .onNodeWithContentDescription(
                dayName(date.toString()),
            ).performScrollTo()
            .performTouchInput { doubleClick() }
        compose.onNodeWithText(relativeIsoRange(date.toString(), today.toString())).assertIsDisplayed()
        compose.onNodeWithText("Done").assertIsEnabled().performClick()
        compose
            .appliedDateRange(date.toString(), today.toString())
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun doubleTapTodaySelectsOneDayAndHighlightsTodayShortcut() {
        compose.openDateRange()
        val today = LocalDate.now()
        compose
            .onNodeWithContentDescription(
                dayName(today.toString()),
            ).performScrollTo()
            .performTouchInput { doubleClick() }
        compose.onNodeWithText("Today → Today").assertIsDisplayed()
        compose.onNodeWithText("Today").assertIsSelected()
    }

    @Test
    fun futureDatesAreAbsentAndTodayRemainsSelectable() {
        compose.openDateRange()
        val today = LocalDate.now()
        compose.onNodeWithContentDescription(dayName(today.toString())).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription(dayName(today.plusDays(1).toString())).assertDoesNotExist()
        compose.onNodeWithContentDescription("Next month").assertIsNotEnabled()
    }
}
