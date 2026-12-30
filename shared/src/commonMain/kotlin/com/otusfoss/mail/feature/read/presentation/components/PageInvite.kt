package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.mail.read.components.InviteItem
import com.otusfoss.core.designsystem.mail.read.components.MailWord
import com.otusfoss.core.designsystem.mail.read.components.pullsOpen
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.calendars.presentation.components.CalendarSheet
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.isInvite
import com.otusfoss.mail.feature.read.domain.Invite
import com.otusfoss.mail.feature.read.domain.InviteFile
import com.otusfoss.mail.feature.read.domain.InviteKind
import com.otusfoss.mail.feature.read.presentation.InviteCardState
import com.otusfoss.mail.feature.read.presentation.InviteDates
import com.otusfoss.mail.feature.read.presentation.OpenPart
import com.otusfoss.mail.feature.read.presentation.label
import com.otusfoss.mail.feature.read.presentation.toggle

/** The invite in one of [page]'s files; null until it was looked up, and in Spam. */
internal fun pageInvite(
    lines: PageLines,
    page: MailMessage,
    content: MessageContent?,
): PageFact.Invite? {
    if (lines.inviteFile(page, content) == null) return null
    return lines.act.invites
        .of(page.id)
        ?.let { PageFact.Invite(it, OpenPart(page.id, OpenPart.Kind.Invite)) }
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
    val part = OpenPart(page.id, OpenPart.Kind.Invite)
    InviteItem(
        content,
        card.invite.dayView,
        open = lines.shown == part,
        onToggle = { lines.state.toggle(page.id, OpenPart.Kind.Invite) },
        modifier = Modifier.pullsOpen(part.takeIf { lines.state.open != it }),
    )
}

/** Where the event of [card] goes, among the calendars the user can write to. */
@Composable
internal fun InviteCalendarSheet(card: InviteCardState) {
    if (!card.picking) return
    CalendarSheet(card.invite.calendars, card.invite.calendar, card::pick) { card.picking = false }
}

/**
 * [invite] among the words: when it is and, where its organizer asks for one, the answer. A narrowing cell
 * drops the time, then the day, so the answer stays longest.
 */
internal fun inviteWord(
    key: Any,
    invite: Invite,
    dates: InviteDates,
    pulls: OpenPart,
    onOpen: () -> Unit,
): MailWord {
    val answer =
        if (invite.kind == InviteKind.Invitation) invite.answer?.label(chosen = true) ?: "Pending" else null
    val times = dates.short(invite.time)
    val labels = if (answer == null) times else times.map { "$it · $answer" } + answer
    return MailWord(
        key,
        Res.drawable.symbol_event,
        labels.first(),
        shorter = labels.drop(1),
        spoken = listOfNotNull(invite.kind.spoken, dates.label(invite.time), answer).joinToString(", "),
        onClickLabel = "Show the event",
        onClick = onOpen,
        pulls = pulls,
    )
}

/** What a screen reader calls the event before it says when it is. */
private val InviteKind.spoken: String
    get() =
        when (this) {
            InviteKind.Invitation -> "Invitation"
            InviteKind.Event -> "Event"
            InviteKind.Cancelled -> "Cancelled event"
            InviteKind.Over -> "Past event"
        }
