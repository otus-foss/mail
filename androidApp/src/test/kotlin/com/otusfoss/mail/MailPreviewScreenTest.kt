package com.otusfoss.mail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A held row's preview over a list whose mail changes, whose screen is recreated, or which selects. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class MailPreviewScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private var messages by mutableStateOf(previewMail)

    @Test
    fun aRecreatedScreenKeepsThePreview() {
        // Leaving the composition and coming back restores what a turned device would.
        var shown by mutableStateOf(true)
        compose.show {
            rememberSaveableStateHolder().let { if (shown) it.SaveableStateProvider("inbox") { PreviewInbox() } }
        }
        compose.hold(INVOICE)
        shown = false
        compose.waitForIdle()
        compose.onNode(isDialog()).assertDoesNotExist()
        shown = true
        compose.waitForIdle()
        compose.onNode(isDialog()).assertExists()
        compose.onNodeWithText("Payment within 14 days", substring = true).assertIsDisplayed()
    }

    @Test
    fun aMailThatLeavesTheListTakesItsPreviewAlong() {
        compose.show { PreviewInbox(messages) }
        compose.hold(INVOICE)
        compose.onNode(isDialog()).assertExists()
        messages = messages - previewText
        compose.waitForIdle()
        compose.onNode(isDialog()).assertDoesNotExist()
    }

    @Test
    fun aHoldAndDragWhileSelectingAddsRowsWithoutAPreview() {
        compose.show { PreviewInbox() }
        compose.startSelecting("Q4 launch plan")
        drag(from = "Invoice 1042 for September")
        compose.onNode(isDialog()).assertDoesNotExist()
        listOf("Q4 launch plan", "Invoice 1042 for September", INVOICE).forEach {
            compose.onNode(hasText(it) and isSelected()).assertIsDisplayed()
        }
    }

    @Test
    fun aHoldAndDragWithNothingSelectedOnlyPreviews() {
        compose.show { PreviewInbox() }
        drag(from = "Invoice 1042 for September")
        compose.onNode(isDialog()).assertExists()
        compose.onNode(isSelected()).assertDoesNotExist()
    }

    @Test
    fun aHitInTheSearchRoomPreviewsWithoutSelect() {
        compose.show { PreviewInbox() }
        compose.openSearch()
        compose.searchField().performTextInput("october")
        compose.waitForIdle()
        val hits = compose.onAllNodes(hasText(INVOICE))
        hits[hits.fetchSemanticsNodes().lastIndex].performTouchInput {
            down(center)
            advanceEventTime(HOLD_MILLIS)
            up()
        }
        compose.waitForIdle()
        compose.onNode(isDialog()).assertExists()
        compose.onNodeWithText("Reply").assertIsDisplayed()
        compose.onNodeWithText("Select").assertDoesNotExist()
    }

    /** Holds the row with the text [from], then drags down over the row below it. */
    private fun drag(from: String) {
        compose.onNodeWithText(from).performTouchInput {
            down(center)
            advanceEventTime(HOLD_MILLIS)
            moveBy(Offset(0f, 1f))
            repeat(STEPS) { moveBy(Offset(0f, (ROW / STEPS).dp.toPx())) }
            up()
        }
        compose.waitForIdle()
    }

    private companion object {
        const val INVOICE = "Invoice October"
        const val HOLD_MILLIS = 1_000L
        const val ROW = 64
        const val STEPS = 8
    }
}
