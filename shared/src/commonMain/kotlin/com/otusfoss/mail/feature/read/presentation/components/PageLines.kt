package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.getValue
import com.otusfoss.core.designsystem.mail.read.components.DockPull
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.inJunk
import com.otusfoss.mail.feature.read.presentation.OpenPart
import com.otusfoss.mail.feature.read.presentation.ReadState
import kotlinx.datetime.LocalDate

/**
 * What the item and the words on the card above the bar show: the [row] the list shows, every folder of its
 * account by id, the user's [own] addresses, [today], which dates are shown against, and how a code's
 * Delete deletes the conversation ([onDelete]), null where it cannot.
 */
internal class ReadLineSource(
    val row: MailMessage,
    val folders: Map<String, MessageFolder>,
    val own: OwnAddresses,
    val today: LocalDate,
    val onDelete: (() -> Unit)?,
)

/**
 * The item and the words of every page of [state]'s conversation: what they say, from [source] and how
 * pages [look], what they [act] on, the conversation's [reminder], which a deadline's item shows and
 * changes, and [turnTo], which shows another page. A finger can [pull] a part of the card open.
 */
internal class PageLines(
    val state: ReadState,
    val source: ReadLineSource,
    val act: ReadLineActions,
    val look: ReadPageLook,
    val reminder: DateReminder,
    val turnTo: (Int) -> Unit,
    val pull: DockPull,
) {
    /** The part the card is drawn with: the one a finger pulls open, else the open one. */
    val shown: OpenPart? get() = pull.held as? OpenPart ?: state.open

    fun shows(
        owner: String,
        kind: OpenPart.Kind,
    ): Boolean = shown == OpenPart(owner, kind)

    /** Whether the row groups a parcel's mails, which the parcel lists in place of the history. */
    val grouped: Boolean get() =
        source.row.conversation
            ?.shipmentPages
            ?.isNotEmpty() == true

    /** Whether the pages are messages of one conversation, which a word counts. */
    val conversation: Boolean get() = !grouped && state.messageCount(source.row) > 1

    fun inJunk(page: MailMessage): Boolean =
        page.location.mailboxRole == MailboxRole.Junk || inJunk(page.location.mailboxIds, source.folders)

    fun inSent(page: MailMessage): Boolean =
        page.location.mailboxIds.any { source.folders[it]?.role == MailboxRole.Sent }
}

/** How many messages [row]'s Read view pages through; until the pages load, the row's count says. */
internal fun ReadState.messageCount(row: MailMessage): Int =
    if (loaded) pages.size else row.conversation?.messageCount ?: 1
