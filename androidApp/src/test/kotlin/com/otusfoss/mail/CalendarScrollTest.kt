package com.otusfoss.mail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class CalendarScrollTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun useIsoDateDisplay() {
        compose.runOnUiThread { compose.activity.showIsoDateApp() }
    }

    @Test
    fun verticalDragScrollsPartOfAMonthWithoutChangingTheRange() {
        compose.openDateRange()
        compose.onNodeWithText("Today").performClick()
        val today = LocalDate.now()
        compose.onNodeWithContentDescription("Previous month").performClick()
        val first = compose.onNodeWithContentDescription(dayName(today.minusMonths(1).withDayOfMonth(8).toString()))
        val initial = first.fetchSemanticsNode().boundsInRoot.top
        val calendar = compose.onNodeWithContentDescription("Calendar months")
        calendar.performTouchInput {
            down(Offset(center.x, height * 0.75f))
            moveBy(Offset(0f, -60f), delayMillis = 150)
            moveBy(Offset(0f, -30f), delayMillis = 150)
            // End without fling velocity so settling must retain the partial month offset.
            moveBy(Offset.Zero, delayMillis = 200)
            up()
        }
        val moved = first.fetchSemanticsNode().boundsInRoot.top
        assertTrue("The list must keep a partial month scroll instead of snapping", moved < initial)
        compose.onNodeWithText("Today → Today").assertIsDisplayed()
        val previous = today.minusMonths(1)
        val heading = "${previous.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${previous.year}"
        val date = previous.withDayOfMonth(1).toString()
        calendar.performScrollToNode(hasContentDescription(dayName(date)))
        val marker = compose.onNodeWithContentDescription(dayName(date))
        val offset = marker.fetchSemanticsNode().boundsInRoot.top - calendar.fetchSemanticsNode().boundsInRoot.top
        calendar.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, offset) }
        compose.onNode(hasText(heading) and hasClickAction()).assertIsDisplayed()
        compose.onNodeWithText("Today → Today").assertIsDisplayed()
    }
}
