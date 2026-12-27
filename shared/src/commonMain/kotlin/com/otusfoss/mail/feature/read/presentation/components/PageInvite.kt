package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.otusfoss.core.designsystem.mail.read.components.InviteItem
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.calendars.presentation.components.CalendarSheet
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.isFromFileAlone
import com.otusfoss.mail.core.dates.presentation.calendarDate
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
    val changes = lines.act.services.events.changes[page.key]
    val dates = lines.act.dates
    val bookings =
        dates[page.key]
            .filter { it.uid != null && it.booking != null && !it.isFromFileAlone }
            .map { dates.calendarDate(DatedMail(page.key, it)) }
    LaunchedEffect(invites, page.id, file.blobId, changes, bookings) {
        invites.load(InviteFile(page, file, bookings), changes)
    }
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
    CalendarSheet(card.invite.calendars, card.invite.calendar, card::pick) { card.picking = false }
}
