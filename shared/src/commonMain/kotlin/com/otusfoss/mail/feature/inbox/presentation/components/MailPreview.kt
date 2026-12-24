package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFocusManager
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.mail.inbox.components.MailPreviewHeader
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.PreviewCard
import com.otusfoss.core.designsystem.shared.overlays.components.PreviewOverlay
import com.otusfoss.core.designsystem.shared.overlays.components.rememberConfirmation
import com.otusfoss.core.designsystem.theme.tokens.rows.EntryTokens
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.core.messages.presentation.actions.ActionSubject
import com.otusfoss.mail.core.messages.presentation.actions.MoveOptions
import com.otusfoss.mail.core.messages.presentation.actions.PageSubject
import com.otusfoss.mail.core.messages.presentation.actions.offer
import com.otusfoss.mail.core.messages.presentation.actions.symbol
import com.otusfoss.mail.core.messages.presentation.components.SenderAvatar
import com.otusfoss.mail.core.messages.presentation.components.mailToday
import com.otusfoss.mail.core.messages.presentation.shortLabel
import com.otusfoss.mail.feature.inbox.presentation.InboxContext
import com.otusfoss.mail.feature.inbox.presentation.shownSubject

/**
 * The preview of the row the user holds in [rows], over the list: who it is from, its subject and
 * date, and its body, with what the user most often does with a mail in a menu. It leaves the mail
 * unread; only opening it, by a tap on the card, marks it as the row's own tap does.
 */
@Composable
internal fun MailPreview(
    rows: InboxRows,
    page: InboxContext,
    actions: MessageActions?,
    dateFormatter: DateFormatter,
) {
    val confirmation = rememberConfirmation()
    val today = mailToday()
    val hold = rows.preview
    // The mail with its full text once the body has loaded, so a reply from here quotes all of it.
    var loaded by remember(rows.previewed?.id) { mutableStateOf<MailMessage?>(null) }
    val focus = LocalFocusManager.current
    // A search's keyboard would take the preview's room.
    LaunchedEffect(rows.previewed != null) { if (rows.previewed != null) focus.clearFocus() }
    PreviewOverlay(
        rows.previewed,
        hold::place,
        PreviewCard(
            PREVIEW,
            header = {
                MailPreviewHeader(
                    it.shownSubject,
                    it.sender.shownName,
                    dateFormatter.shortLabel(it.received, today),
                ) { SenderAvatar(it.sender, EntryTokens.avatarSize) }
            },
            body = { message -> page.previewBody.Show(message) { loaded = it } },
        ),
        actions = { message ->
            val subject =
                ActionSubject(
                    actions,
                    listOf(message),
                    moves = MoveOptions(rows.sheets.move::choose),
                    // The preview offers no Forward.
                    page =
                        PageSubject(
                            loaded ?: message,
                            actions?.cleanup?.role?.invoke(message),
                            page.onCompose,
                            onForward = {},
                        ),
                )
            val offered =
                PREVIEW_ACTIONS.mapNotNull(subject::offer).map {
                    UiAction(it.label, it.symbol) { confirmation.run(it.confirm, it.run) }
                }
            // The list is out of sight behind the search room, and so would be what is selected in it.
            val select = UiAction(SELECT, MailAction.SelectAll.symbol) { rows.gestures.onToggle(message) }
            offered + listOfNotNull(select.takeUnless { hold.inSearch })
        },
        onOpen = {
            hold.end()
            rows.gestures.tap(it)
        },
        onDismiss = hold::end,
    )
    confirmation.Dialog()
}

private val PREVIEW_ACTIONS =
    listOf(MailAction.Reply, MailAction.Read, MailAction.Archive, MailAction.Trash, MailAction.Move)

/** What holding a row opens, which screen readers call it by too. */
internal const val PREVIEW = "Preview"

/** Starts selecting with one row, from its preview or as its row's own action for screen readers. */
internal const val SELECT = "Select"
