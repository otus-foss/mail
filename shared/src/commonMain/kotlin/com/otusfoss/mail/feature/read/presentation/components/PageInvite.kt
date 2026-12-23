package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.otusfoss.core.designsystem.mail.read.components.InviteItem
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.isInvite
import com.otusfoss.mail.feature.read.domain.InviteFile
import com.otusfoss.mail.feature.read.presentation.GrownReadLine
import com.otusfoss.mail.feature.read.presentation.InviteCardState
import com.otusfoss.mail.feature.read.presentation.InviteDates

/** The invite in one of [page]'s files, looked up when the page first shows it; null until found, and in Spam. */
@Composable
internal fun pageInvite(
    lines: PageLines,
    page: MailMessage,
    content: MessageContent?,
): InviteCardState? {
    val file = content?.attachments.orEmpty().firstOrNull { it.isInvite }
    if (file == null || lines.inJunk(page)) return null
    val invites = lines.act.invites
    LaunchedEffect(invites, page.id, file.blobId) { invites.load(InviteFile(page, file)) }
    return invites.of(page.id)
}

/** The invite of [card] with its answers; a tap grows it into the day it falls on. */
@Composable
internal fun PageInviteItem(
    lines: PageLines,
    card: InviteCardState,
) {
    val grow = rememberGrow(lines.state)
    val content = card.content(InviteDates(LocalDateFormatter.current, lines.source.today))
    InviteItem(content, { grow.open(GrownReadLine.Kind.Invite) }, grow.modifier)
}

/** Where the event of [card] goes, among the calendars the user can write to. */
@Composable
internal fun InviteCalendarSheet(card: InviteCardState) {
    if (!card.picking) return
    val invite = card.invite
    ChoiceSheet(
        "Calendar",
        ChoiceOptions(invite.calendars, invite.calendar),
        row = { ChoiceRow(it.name, swatch = it.tint) },
        onSelect = card::pick,
        onDismiss = { card.picking = false },
    )
}
