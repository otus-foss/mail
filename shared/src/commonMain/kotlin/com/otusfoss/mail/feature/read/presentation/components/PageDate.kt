package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.codes.domain.previewCode
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.conversationDate
import com.otusfoss.mail.core.dates.domain.isFromFileAlone
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.byMail
import com.otusfoss.mail.core.messages.domain.isInvite
import com.otusfoss.mail.core.tracking.domain.previewShipment
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.ReadState
import kotlinx.datetime.LocalDate

/**
 * The date the conversation of [row] names on [today], which a line shows. Until the pages load,
 * the row knows the thread's emails and their mailboxes, so the line does not appear late and names
 * what the row does.
 */
internal fun ReadState.countingDate(
    row: MailMessage,
    folders: Map<String, MessageFolder>,
    today: LocalDate,
    dates: MailDates,
): DatedMail? {
    val newestFirst = row.byMail(threadMailboxes(row))
    return conversationDate(newestFirst, folders, today, dates::speaksFor) { dates[it] }
}

/**
 * The conversation's date as [page] shows it; none while a fact of the page's own has [taken] its
 * place. While such a fact is awaited, a date that is not on screen yet waits, so that it does not
 * show for a moment. A date that only the page's calendar file gave is left to the invite, as long
 * as that may still come.
 */
@Composable
internal fun pageDate(
    lines: PageLines,
    page: MailMessage,
    taken: Boolean,
): PageFact.Date? {
    var showing by remember(page.id) { mutableStateOf(false) }
    val source = lines.source
    val held = taken || (!showing && lines.awaitsFact(page))
    val counted =
        if (held) null else lines.state.countingDate(source.row, source.folders, source.today, lines.act.dates)
    val dated = counted?.takeUnless { it.mail == page.key && it.date.isFromFileAlone && lines.awaitsInvite(page) }
    SideEffect { showing = dated != null }
    return dated?.let { PageFact.Date(it, source.today) }
}

/**
 * Whether [page] may still get a fact of its own, which would take the date's place: the row says
 * that its mail has a code, a parcel or an invite and the body has not arrived, or the body has and
 * its invite file is still being read. Junk shows only a code.
 */
private fun PageLines.awaitsFact(page: MailMessage): Boolean =
    when (state.bodies.body(page)) {
        PageBody.Loading -> {
            page.previewCode() != null ||
                (!inJunk(page) && (page.attributes.invite || grouped || page.previewShipment() != null))
        }

        is PageBody.Loaded -> {
            awaitsInvite(page)
        }

        PageBody.Failed -> {
            false
        }
    }

/**
 * Whether the invite in [page]'s calendar file may still come: the body is on its way, or the file
 * is still being looked at. Junk shows none.
 */
private fun PageLines.awaitsInvite(page: MailMessage): Boolean =
    !inJunk(page) &&
        when (val body = state.bodies.body(page)) {
            PageBody.Loading -> true
            is PageBody.Loaded -> body.content.attachments.any { it.isInvite } && act.invites.awaits(page.id)
            PageBody.Failed -> false
        }
