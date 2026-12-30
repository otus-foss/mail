package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.theme.colors.OtusPalette
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.feature.read.domain.InviteAnswer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** An invitation answered from the open mail, with the app's toasts above it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InviteUndoTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val invites = FakeInvites(InviteFixtures.invite)

    private fun show(palette: OtusPalette = OtusPalette.Otus) {
        compose.showDated(InviteFixtures.mail, InviteFixtures.read(invites, CoroutineScope(Dispatchers.Main)), palette)
        compose.waitForNode(hasText("Accept"))
    }

    /** Taps [label] and lets what it starts settle, on a clock that then stands still so no toast runs out. */
    private fun tap(label: String) {
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText(label).performClick()
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)
    }

    @Test
    fun anAnswerIsSentOnceItCanNoLongerBeTakenBack() {
        show()
        tap("Accept")
        compose.onNodeWithText("Invitation accepted").assertIsDisplayed()
        compose.onNodeWithText("Decline").assertDoesNotExist()
        compose.screenshot("read/invite_undo")
        assertEquals(emptyList<String>(), invites.sent)

        compose.mainClock.advanceTimeBy(UNDO_MILLIS)

        compose.onNodeWithText("Invitation accepted").assertDoesNotExist()
        assertEquals(listOf("work ${InviteAnswer.Accepted}"), invites.sent)
        compose.onNodeWithText("· Accepted", substring = true).assertIsDisplayed()
    }

    @Test
    fun undoBringsTheAnswersBack() {
        show(palette(ThemeBase.Light))
        tap("Decline")
        compose.screenshot("read/invite_undo_light")
        tap("Undo")

        compose.onNodeWithText("Undo").assertDoesNotExist()
        compose.onNodeWithText("Accept").assertIsDisplayed()
        compose.onNodeWithText("Decline").assertIsDisplayed()
        assertEquals(emptyList<String>(), invites.sent)
    }

    @Test
    fun theToastStaysAboveTheOpenDay() {
        show()
        compose.onNodeWithText("Free").performClick()
        compose.waitForIdle()
        tap("Accept")
        compose.screenshot("read/invite_undo_open")
        val undo = compose.onNodeWithText("Undo").getBoundsInRoot()
        val accepted = compose.onNodeWithText("Accepted").getBoundsInRoot()
        assertTrue("the toast covers the answers", undo.bottom <= accepted.top)
    }

    private companion object {
        /** Longer than any motion, and shorter than a toast stays. */
        const val SETTLE_MILLIS = 1_000L

        /** How long the toast stays, and more than its fade takes. */
        const val UNDO_MILLIS = 7_000L
    }
}
