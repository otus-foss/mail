package com.otusfoss.mail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.OtusPalette
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.presentation.MoveTarget
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.feature.inbox.presentation.components.PreviewBody
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import com.otusfoss.mail.feature.read.presentation.components.MessagePreviewBody
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.minus

private val yesterday = PinnedToday.minus(DatePeriod(days = 1)).toString()

/** A short text mail. */
internal val previewText = ReadViewFixtures.invoice.copy(received = ReceivedAt(yesterday, "18:20"))

/** A designed mail with a remote image. */
internal val previewHtml =
    ReadViewFixtures.digest.copy(
        subject = "Weekly digest",
        received = ReceivedAt(yesterday, "07:00"),
    )

/** Mail to preview among the rest of the inbox, dated so both show without scrolling. */
internal val previewMail: List<MailMessage> = ControlPanelFixtures.messages + previewText + previewHtml

/** The system folders mail can move to, so every action of a bar is on. */
internal val systemFolders =
    listOf(
        MoveTarget("in", listOf("Inbox"), MailboxRole.Inbox),
        MoveTarget("ar", listOf("Archive"), MailboxRole.Archive),
        MoveTarget("tr", listOf("Trash"), MailboxRole.Trash),
    )

/** The inbox of [messages] in [palette], at [fontScale], whose previews load as [read] says. */
@Composable
internal fun PreviewInbox(
    messages: List<MailMessage> = previewMail,
    palette: OtusPalette = OtusPalette.Otus,
    fontScale: Float = 1f,
    read: ReadContextBuilder.() -> Unit = {},
) {
    val context = ReadViewFixtures.read(emptyList(), block = read)
    val density = LocalDensity.current.density
    OtusTheme(palette) {
        CompositionLocalProvider(
            LocalToday provides PinnedToday,
            LocalDensity provides Density(density, fontScale),
        ) {
            InboxScreen(
                messages,
                context =
                    inboxContext {
                        previewBody =
                            PreviewBody { message, onLoaded -> MessagePreviewBody(message, context, onLoaded) }
                    },
                messageActions = ReadViewFixtures.actions(systemFolders),
            )
        }
    }
}

/** The open preview of a held row. */
internal val previewPane = SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Preview")

/** Holds the row with [text], which opens its preview while nothing is selected. */
internal fun ComposeTestRule.hold(text: String) {
    onNodeWithText(text).performTouchInput { longClick() }
    waitForIdle()
}

/**
 * Runs the open preview's [action]. The menu takes no taps until it has stayed in place for a moment,
 * and the mail's body moves it once more when it loads. So this taps again while the preview is open.
 */
internal fun ComposeTestRule.previewAction(action: String) =
    waitFor {
        mainClock.advanceTimeBy(MENU_SETTLES_MILLIS)
        onNode(hasText(action) and hasClickAction()).performClick()
        onAllNodes(previewPane).fetchSemanticsNodes().isEmpty()
    }

/** Starts selecting with the row with [text], from its preview. */
internal fun ComposeTestRule.startSelecting(text: String) {
    hold(text)
    previewAction("Select")
}

private const val MENU_SETTLES_MILLIS = 300L
