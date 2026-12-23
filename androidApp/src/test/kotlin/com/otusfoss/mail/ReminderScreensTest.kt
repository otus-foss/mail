package com.otusfoss.mail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.core.reminders.presentation.components.ReminderSheet
import com.otusfoss.mail.feature.inbox.presentation.InboxStatus
import com.otusfoss.mail.feature.inbox.presentation.ListBase
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The Remind me sheet, the Reminders page, and the Inbox row of mail that came back. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class ReminderScreensTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val now = PinnedToday.atTime(10, 30)
    private val waiting =
        listOf(
            LocalDateTime(2026, 11, 1, 8, 0),
            LocalDateTime(2026, 11, 2, 8, 0),
            LocalDateTime(2026, 11, 20, 14, 30),
        ).zip(ControlPanelFixtures.messages) { at, mail -> mail.copy(placedBy = RowPlacement(at, upcoming = true)) }
    private val inbox =
        ControlPanelFixtures.messages.let { rows ->
            val back = rows[4].copy(placedBy = RowPlacement(PinnedToday.atTime(10, 0)), returnedLine = "Reminder")
            listOf(back) + (rows - rows[4])
        }

    @Test
    fun theSheetOffersTimes() {
        showSheet(chosen = null)
        compose.onNodeWithText("Remove reminder").assertDoesNotExist()
        compose.screenshot("reminders/sheet")
    }

    @Test
    fun theSheetOfWaitingMailChecksItsTimeAndCanRemoveIt() {
        var answer: LocalDateTime? = now
        showSheet(chosen = LocalDateTime(2026, 11, 2, 8, 0)) { answer = it }
        compose.screenshot("reminders/sheet_chosen")
        compose.onNodeWithText("Remove reminder").performClick()
        compose.waitForIdle()
        assertEquals(null, answer)
    }

    @Test
    fun theReminders() =
        listOf(ThemeBase.Otus, ThemeBase.Light, ThemeBase.Black).forEach { base ->
            showPage(waiting, base)
            compose.screenshot("reminders/page_${base.name.lowercase()}")
        }

    @Test
    fun noReminders() {
        showPage(emptyList())
        compose.onNodeWithText("No reminders").assertExists()
        compose.screenshot("reminders/page_empty")
    }

    @Test
    fun mailThatCameBack() =
        listOf(ThemeBase.Otus, ThemeBase.Light, ThemeBase.Black).forEach { base ->
            showInbox(base)
            compose.onNode(hasText("Reminder", substring = true)).assertExists()
            compose.screenshot("reminders/returned_${base.name.lowercase()}")
        }

    @Test
    fun mailThatCameBackInLargeType() {
        RuntimeEnvironment.setFontScale(2f)
        showInbox()
        compose.screenshot("reminders/returned_large_type")
    }

    @Test
    fun mailThatCameBackRightToLeft() {
        show { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Inbox() } }
        compose.screenshot("reminders/returned_rtl")
    }

    private fun showSheet(
        chosen: LocalDateTime?,
        onRemind: (LocalDateTime?) -> Unit = {},
    ) = show { ReminderSheet(now, chosen, onRemind, onDismiss = {}) }

    private fun showInbox(base: ThemeBase = ThemeBase.Otus) = show(base) { Inbox() }

    @Composable
    private fun Inbox() = InboxScreen(inbox, context = inboxContext {})

    private fun showPage(
        rows: List<MailMessage>,
        base: ThemeBase = ThemeBase.Otus,
    ) {
        val page = ListBase.reminders(emptyList())
        show(base) {
            InboxScreen(
                rows,
                status = InboxStatus(connected = true),
                context =
                    inboxContext {
                        title = page.title
                        emptyTitle = page.emptyTitle
                        emptyHint = page.emptyHint
                        searchPrompt = page.searchPrompt
                    },
            )
        }
    }

    private fun show(
        base: ThemeBase = ThemeBase.Otus,
        content: @Composable () -> Unit,
    ) {
        compose.show {
            OtusTheme(palette(base)) {
                CompositionLocalProvider(LocalToday provides PinnedToday) {
                    Box(Modifier.fillMaxSize().background(OtusColors.bgRegular)) { content() }
                }
            }
        }
        compose.waitForIdle()
    }
}
