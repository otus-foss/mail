package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.otusfoss.core.designsystem.mail.read.components.InviteItem
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.calendars.presentation.components.CalendarSheet
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.isInvite
import com.otusfoss.mail.feature.read.domain.InviteFile
import com.otusfoss.mail.feature.read.presentation.InviteCardState
import com.otusfoss.mail.feature.read.presentation.InviteDates
import com.otusfoss.mail.feature.read.presentation.OpenPart
import com.otusfoss.mail.feature.read.presentation.isOpen
import com.otusfoss.mail.feature.read.presentation.toggle

/** The invite in one of [page]'s files; null until it was looked up, and in Spam. */
internal fun pageInvite(
    lines: PageLines,
    page: MailMessage,
    content: MessageContent?,
): PageFact.Invite? {
    if (lines.inviteFile(page, content) == null) return null
    val opened = lines.state.isOpen(page.id, OpenPart.Kind.Invite)
    return lines.act.invites
        .of(page.id)
        ?.let { PageFact.Invite(it, opened) }
}

/** Reads the invite in one of [page]'s files, again after a change of its event. */
@Composable
internal fun LookUpInvite(
    lines: PageLines,
    page: MailMessage,
    content: MessageContent?,
) {
    val file = lines.inviteFile(page, content) ?: return
    val invites = lines.act.invites
    val changes = lines.act.services.events.changes[page.key]
    LaunchedEffect(invites, page.id, file.blobId, changes) { invites.load(InviteFile(page, file), changes) }
}

private fun PageLines.inviteFile(
    page: MailMessage,
    content: MessageContent?,
): MailAttachment? = content?.attachments?.firstOrNull { it.isInvite }?.takeUnless { inJunk(page) }

/**
 * The invite of [card] in [page] with its answers; a tap opens the day it falls on. Answering leaves the
 * day open, so the user sees the event land in it.
 */
@Composable
internal fun PageInviteItem(
    lines: PageLines,
    page: MailMessage,
    card: InviteCardState,
) {
    val content = card.content(InviteDates(LocalDateFormatter.current, lines.source.today))
    val open = lines.state.isOpen(page.id, OpenPart.Kind.Invite)
    InviteItem(content, card.invite.dayView, open, { lines.state.toggle(page.id, OpenPart.Kind.Invite) })
}

/** Where the event of [card] goes, among the calendars the user can write to. */
@Composable
internal fun InviteCalendarSheet(card: InviteCardState) {
    if (!card.picking) return
    CalendarSheet(card.invite.calendars, card.invite.calendar, card::pick) { card.picking = false }
}
