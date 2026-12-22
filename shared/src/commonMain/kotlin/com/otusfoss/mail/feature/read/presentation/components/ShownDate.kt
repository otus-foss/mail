package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.updateTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.conversationDate
import com.otusfoss.mail.core.dates.domain.isFromFileAlone
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.byMail
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.read.presentation.ReadState
import kotlinx.datetime.LocalDate

/** A conversation's date as its strip shows it on [today]; a strip on its way out keeps the day it showed. */
internal data class ShownDate(
    val dated: DatedMail,
    val today: LocalDate,
)

/**
 * The date the conversation of [row] names on [today], which its strip shows. Until the pages load,
 * the row knows the thread's emails and their mailboxes, so the strip does not appear late and names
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
 * The date strip as it comes and goes; none while another strip has [taken] its place. That starts
 * a new transition, so turning to such a page and back swaps the strips at once. While another strip
 * is [awaited], a date that is not on screen yet waits, so that it does not show for a moment. A date
 * that only the calendar file of the mail on screen, [page], gave has no strip, also while its
 * invite card is not there.
 */
@Composable
internal fun dateTransition(
    state: ReadState,
    source: ReadStripSource,
    dates: MailDates,
    taken: Boolean,
    awaited: Boolean,
    page: MessageKey,
): Transition<ShownDate?> {
    var showing by remember { mutableStateOf(false) }
    return key(taken) {
        val counted =
            if (taken ||
                (awaited && !showing)
            ) {
                null
            } else {
                state.countingDate(source.row, source.folders, source.today, dates)
            }
        val dated = counted?.takeUnless { it.mail == page && it.date.isFromFileAlone }
        SideEffect { showing = dated != null }
        updateTransition(dated?.let { ShownDate(it, source.today) }, "date strip")
    }
}
