package com.otusfoss.mail

import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.feature.read.domain.Invite
import com.otusfoss.mail.feature.read.domain.InviteAnswer
import com.otusfoss.mail.feature.read.domain.InviteKind
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InviteLineTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val invite = InviteFixtures.invite
    private val moved =
        invite.copy(
            time = InviteFixtures.time(14 to 0, 15 to 30, day = 15),
            movedFrom = invite.time,
            stored = true,
            day = emptyList(),
        )

    private lateinit var read: MutableState<ReadContext>
    private val toasts = ToastState()

    private fun context(invites: FakeInvites) = InviteFixtures.read(invites, CoroutineScope(Dispatchers.Main), toasts)

    private fun show(
        invite: Invite,
        theme: ThemeBase = ThemeBase.Otus,
    ): FakeInvites {
        val invites = FakeInvites(invite)
        read = mutableStateOf(context(invites))
        compose.show {
            OtusTheme(palette(theme)) {
                ProvideTextStyle(panelTextStyle()) {
                    val actions = ReadViewFixtures.actions()
                    MessageScreen(InviteFixtures.mail, actions, read.value, onClose = {})
                }
            }
        }
        compose.withStatusBar()
        compose.waitForNode(hasText("Oct 1", substring = true) or hasText("Cancelled by", substring = true))
        return invites
    }

    private fun tap(label: String) {
        compose.onNodeWithText(label).performClick()
        compose.waitForIdle()
    }

    /** Lets the toast of the last answer go, as when its time is up. */
    private fun closeToast() {
        compose.runOnUiThread {
            toasts.messages
                .last()
                .onClose
                ?.invoke()
        }
        compose.waitForIdle()
    }

    private val event = hasContentDescription("Poster design review, 14:00 to 15:30, Studio 3")

    @Test
    fun anInviteIsAnsweredFromTheOpenMail() {
        val invites = show(invite)
        compose.onNodeWithText("Free").assertIsDisplayed()
        compose.screenshot("read/invite")
        tap("Accept")
        // The answered invitation needs no more than a word.
        compose.waitForNode(hasText("· Accepted", substring = true) and isShown())
        compose.waitForNoNode(hasText("Decline"))
        compose.screenshot("read/invite_accepted")
        closeToast()
        assertEquals(listOf("work ${InviteAnswer.Accepted}"), invites.sent)
    }

    @Test
    fun theCardIsLookedUpAgainWhenTheAccountsChangeUnderTheOpenMail() {
        show(invite)

        compose.runOnUiThread { read.value = context(FakeInvites(invite)) }
        compose.waitForIdle()

        compose.waitForNode(hasText("Accept"))
    }

    @Test
    fun tappingTheItemOpensTheDayWhereItCanBeAnsweredToo() {
        show(invite)
        compose.onNodeWithText("Free").clickWithoutTouch()
        compose.onNodeWithText("Free, 30 min after Lunch with Nina").assertIsDisplayed()
        compose.onNode(event).assertIsDisplayed()
        compose.screenshot("read/invite_open")
        tap("Accept")
        compose.onNode(event).assertIsDisplayed()
        compose.screenshot("read/invite_open_accepted")
        compose.back()
        compose.waitForIdle()
        compose.onNodeWithText("· Accepted", substring = true).assertIsDisplayed()
        compose.onNode(event).assertDoesNotExist()
    }

    @Test
    fun aSwipeUpOnAnAnswerOpensTheDayAndAnswersNothing() {
        val invites = show(invite)
        compose.onNodeWithText("Decline").dragUp(100.dp)
        compose.waitForIdle()
        compose.onNode(event).assertIsDisplayed()
        compose.onNodeWithText("Decline").assertIsDisplayed()
        assertEquals(emptyList<String>(), invites.sent)
    }

    @Test
    fun anOverlapIsNamedAndDrawnBesideTheEvent() {
        show(invite.copy(time = InviteFixtures.time(13 to 0, 14 to 30)), ThemeBase.Light)
        compose.screenshot("read/invite_overlap_light")
        compose.onNodeWithText("Overlaps Lunch with Nina").performClick()
        compose.onNodeWithText("Overlaps Lunch with Nina, 12:30 to 13:30").assertIsDisplayed()
        compose.screenshot("read/invite_open_overlap_light")
    }

    @Test
    fun aMovedInviteSaysFromWhere() {
        show(moved, ThemeBase.Black)
        compose.onNodeWithText("Moved").assertIsDisplayed()
        compose.screenshot("read/invite_moved_black")
        compose.onNodeWithText("Thu Oct 15, 14:00 to 15:30").performClick()
        compose.onNodeWithText("Moved from", substring = true).assertIsDisplayed()
    }

    @Test
    fun aCancelledInviteLeavesTheCalendar() {
        val invites = show(invite.copy(kind = InviteKind.Cancelled, stored = true))
        compose.onNodeWithText("Cancelled by Martin Keller").assertIsDisplayed()
        compose.screenshot("read/invite_cancelled")
        tap("Remove")
        compose.onNodeWithText("Remove").assertDoesNotExist()
        assertEquals(listOf("remove"), invites.sent)
    }

    @Test
    fun anAnswerThatDidNotGoOutOffersToTryAgain() {
        val invites = show(invite).apply { online = false }
        tap("Maybe")
        closeToast()
        compose.onNodeWithText("Your answer wasn't sent").assertIsDisplayed()
        compose.screenshot("read/invite_unsent")
        invites.online = true
        tap("Try again")
        compose.waitForNode(hasText("· Maybe", substring = true) and isShown())
        compose.waitForNoNode(hasText("Decline"))
    }

    @Test
    fun theCalendarIsPickedFromTheCard() {
        val invites = show(invite)
        compose.onNodeWithText("Free").performClick()
        compose.onNodeWithText("Work").performClick()
        compose.screenshot("read/invite_calendars")
        compose.onNodeWithText("Exhibitions").performClick()
        compose.onNodeWithText("Done").performClick()
        tap("Accept")
        closeToast()
        assertEquals(listOf("exhibitions ${InviteAnswer.Accepted}"), invites.sent)
    }

    @Test
    @Config(qualifiers = "w740dp-h360dp-land-xhdpi")
    fun aShortScreenKeepsTheHeaderAndTheAnswers() {
        show(invite)
        compose.onNodeWithText("Free").performClick()
        compose.onNodeWithText("Decline").assertIsDisplayed()
        compose.screenshot("read/invite_open_short")
        val header = compose.onNodeWithText("Wed Oct 14, 14:00 to 15:30").fetchSemanticsNode()
        assertEquals("the date is cut off", header.size.height.toFloat(), header.boundsInRoot.height, 1f)
    }
}
