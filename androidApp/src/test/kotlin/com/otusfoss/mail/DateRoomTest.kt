package com.otusfoss.mail

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DateRoomTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val paragraphs = (1..PARAGRAPHS).joinToString("\n\n") { "Absatz $it: die Zähler wurden abgelesen." }
    private val bill = DateScene.bill.copy(body = "$paragraphs\n\nLetzte Zeile")
    private val dates = mailDates("bill" to DateScene.due)

    private fun lastLine(): Float {
        compose.waitForIdle()
        return compose
            .onNode(hasText("Letzte Zeile", substring = true), useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot
            .bottom
    }

    @Test
    fun theTextStaysWhereItIsWhenTheDateGoesAtTheEndOfALongMail() {
        compose.showDated(bill, dateContext(listOf(bill), dates))
        compose.waitForNode(hasText("Due Fri 29 Jan", substring = true) and hasClickAction())
        repeat(SWIPES) {
            compose.onNode(hasText("Letzte Zeile", substring = true), useUnmergedTree = true).performTouchInput {
                swipeUp()
            }
            compose.waitForIdle()
            // A press right after another on the same spot would select text instead.
            compose.mainClock.advanceTimeBy(DOUBLE_TAP_MILLIS)
        }
        val before = lastLine()

        compose.runOnIdle { dates.remove(MessageKey("acc", "bill")) }
        compose.waitForNoNode(hasText("Due Fri 29 Jan", substring = true))

        assertEquals(before, lastLine(), 0f)
    }

    private companion object {
        const val PARAGRAPHS = 40
        const val SWIPES = 8
        const val DOUBLE_TAP_MILLIS = 1_000L
    }
}
