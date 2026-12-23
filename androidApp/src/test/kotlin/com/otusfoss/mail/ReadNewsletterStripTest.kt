package com.otusfoss.mail

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The newsletter strip folding away once it has nothing more to offer. */
@RunWith(RobolectricTestRunner::class)
class ReadNewsletterStripTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val fixtures = ReadViewFixtures
    private val toasts = ToastState()

    /** Opens the digest, from a list with [older] mails waiting. */
    private fun open(older: Int) {
        val context = fixtures.read(listOf(fixtures.digest), toasts = toasts, older = older)
        compose.showRead(fixtures.digest, fixtures.actions(), context, emptySet())
        compose.waitForNode(button("Unsubscribe"))
        compose.waitForText("Mailing list")
    }

    private fun button(label: String) = hasText(label) and hasClickAction()

    /** Taps the button [label], then stops the clock partway through what the tap moves. */
    private fun tapAndStopMidway(label: String) {
        compose.mainClock.autoAdvance = false
        compose.onNode(button(label)).performClick()
        compose.mainClock.advanceTimeBy(MIDWAY_MILLIS)
    }

    private fun finishAndAwaitNo(label: String) {
        compose.mainClock.autoAdvance = true
        compose.waitForNoNode(button(label))
    }

    @Test
    fun archivingFoldsTheStripAwayRatherThanDroppingIt() {
        open(older = 23)
        compose.onNode(button("Unsubscribe")).performClick()
        compose.waitForNode(button("Archive 23"))
        // A button that took another's place takes no press for the time of a double tap.
        compose.mainClock.advanceTimeBy(DOUBLE_TAP_MILLIS)
        tapAndStopMidway("Archive 23")
        compose.onNode(button("Archive 23")).assertExists()
        finishAndAwaitNo("Archive 23")
    }

    @Test
    fun withNothingOlderTheStripFoldsAwayAsItWasAndTakesNoSecondTap() {
        open(older = 0)
        tapAndStopMidway("Unsubscribe")
        // Still the button just tapped, never "Archive 0".
        compose.onNode(button("Unsubscribe")).performClick()
        finishAndAwaitNo("Unsubscribe")
        assertEquals("Unsubscribe toasts", 1, toasts.messages.count { it.text == "Unsubscribed" })
    }

    private companion object {
        /** Partway through the fold, which takes 240 ms. */
        const val MIDWAY_MILLIS = 100L
        const val DOUBLE_TAP_MILLIS = 1_000L
    }
}
