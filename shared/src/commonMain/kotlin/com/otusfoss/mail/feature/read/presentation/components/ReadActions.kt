package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.mail.core.dates.presentation.dayBefore
import com.otusfoss.mail.core.messages.domain.ActionBarPlace
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.replyAction
import com.otusfoss.mail.core.messages.presentation.actions.ActionSubject
import com.otusfoss.mail.core.messages.presentation.actions.MailBar
import com.otusfoss.mail.core.messages.presentation.actions.MoveOptions
import com.otusfoss.mail.core.messages.presentation.actions.OfferedAction
import com.otusfoss.mail.core.messages.presentation.actions.PageExtras
import com.otusfoss.mail.core.messages.presentation.actions.PageSubject
import com.otusfoss.mail.core.messages.presentation.actions.ZenSwitch
import com.otusfoss.mail.core.messages.presentation.actions.barFor
import com.otusfoss.mail.core.messages.presentation.actions.offer
import com.otusfoss.mail.core.messages.presentation.actions.showsSuggestedMove
import com.otusfoss.mail.core.messages.presentation.components.MailActionBar
import com.otusfoss.mail.core.messages.presentation.components.rememberSuggestedMove
import com.otusfoss.mail.core.messages.presentation.components.replyContext

/**
 * What the Read view's actions work on: filing acts on the [row], the whole conversation, while
 * replies follow the [page] on screen. The [bar] is null without [ActionSubject.actions]; then
 * only replies are offered, from the ⋯ menu.
 */
internal class ReadActions(
    val subject: ActionSubject,
    val bar: MailBar?,
)

/**
 * The Read view's actions on the [parts]' row, with the bar's big button replying to all of the
 * [page]'s people or to its sender, and Zen mode through [zen]. A forward carries the page's files.
 * [extras] is what only this view can do with the page. Remind me leads with the day before the
 * date the strip counts, over the account's [folders].
 */
@Composable
internal fun rememberReadActions(
    parts: ReadParts,
    page: MailMessage,
    zen: ZenSwitch,
    extras: PageExtras,
    folders: Map<String, MessageFolder>,
): ReadActions {
    val row = parts.row
    val actions = parts.actions
    val replies = parts.read.replies
    val files = parts.content(page)?.attachments.orEmpty()
    val role = actions?.cleanup?.role?.invoke(row)
    val saved = actions?.saved()
    val wanted = saved?.showsSuggestedMove(ActionBarPlace.Message, role) == true
    val suggestion = rememberSuggestedMove(listOf(row), actions, wanted)
    val subject =
        ActionSubject(
            actions,
            listOf(row),
            moves = MoveOptions(parts.moveChoice::choose, suggestion),
            page = PageSubject(page, role, replies.onCompose, replies.scheduled, zen, files, extras),
            onChosen = parts::close,
            dayBefore = {
                val read = parts.read
                parts.state
                    .countingDate(row, folders, read.display.today(), read.services.dates)
                    ?.date
                    .dayBefore()
            },
        )
    return ReadActions(
        subject,
        saved?.barFor(ActionBarPlace.Message, role, subject::offer, page.replyAction(replies.own)),
    )
}

/** The [bar], with the big button saying who the reply to the [page] goes to, leaving out the [own] addresses. */
@Composable
internal fun ReadActionBar(
    bar: MailBar,
    page: MailMessage,
    own: OwnAddresses,
    onAction: (OfferedAction) -> Unit,
) {
    MailActionBar(bar, onAction, context = replyContext(page, bar.layout.primary, own))
}
