package com.otusfoss.mail

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The date sheet a row's pill opens over the list, which has all the sheet over the open mail has. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DateListSheetTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val calendar = ScreenCalendar()

    private fun tap(text: String) {
        compose.waitForNode(hasText(text))
        compose.onNodeWithText(text).performClick()
    }

    @Test
    fun aTicketIsSavedFromItsRowUnderTheRowsSubject() {
        compose.showDateList(DateListScene.dates, calendar = calendar)

        compose.onAllNodes(hasContentDescription(PILL))[TICKET].performClick()
        tap("Add to calendar")
        tap("Save")

        compose.waitForNoNode(hasText("Remove date"))
        assertEquals("Dein Ticket: Nachtfalter, live", calendar.saved.single().title)
    }

    private companion object {
        const val PILL = "Show the date"

        /** The bill's pill comes before it. */
        const val TICKET = 1
    }
}
