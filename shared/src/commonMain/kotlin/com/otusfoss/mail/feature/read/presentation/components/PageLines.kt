package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.otusfoss.core.designsystem.mail.read.components.ContextLines
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.core.designsystem.shared.rows.elements.Caption
import com.otusfoss.core.designsystem.theme.tokens.content.ReadTokens
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.inJunk
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.ReadState
import kotlinx.datetime.LocalDate

/**
 * What the lines above a page's text show: the [row] the list shows, every folder of its account by
 * id, the folders the list the user [cameFrom] shows it from, the user's [own] addresses, [today],
 * which dates are shown against, how a code's Delete deletes the conversation ([onDelete]), null
 * where it cannot, and a [notice], such as a refused mark.
 */
internal class ReadLineSource(
    val row: MailMessage,
    val folders: Map<String, MessageFolder>,
    val cameFrom: Set<String>,
    val own: OwnAddresses,
    val today: LocalDate,
    val onDelete: (() -> Unit)?,
    val notice: String?,
)

/**
 * The lines of every page of [state]'s conversation: what they say, from [source] and how pages
 * [look], what they [act] on, the conversation's [reminder], which a deadline's line shows and
 * changes, and [turnTo], which shows another page.
 */
internal class PageLines(
    val state: ReadState,
    val source: ReadLineSource,
    val act: ReadLineActions,
    val look: ReadPageLook,
    val reminder: DateReminder,
    val turnTo: (Int) -> Unit,
) {
    /** Whether the row groups a parcel's mails, whose line lists them in place of the history. */
    val grouped: Boolean get() = source.row.shipmentPages.isNotEmpty()

    /** Whether the pages are messages of one conversation, which their first line counts. */
    val conversation: Boolean get() = !grouped && state.messageCount(source.row) > 1

    fun inJunk(page: MailMessage): Boolean =
        page.location.mailboxRole == MailboxRole.Junk || inJunk(page.location.mailboxIds, source.folders)

    fun inSent(page: MailMessage): Boolean =
        page.location.mailboxIds.any { source.folders[it]?.role == MailboxRole.Sent }

    /**
     * The most room the lines of [page] can take, with every line there and open. The text gets it
     * from the start, since an HTML page loads again for more.
     */
    fun room(
        page: MailMessage,
        content: MessageContent?,
        fontScale: Float,
    ): Dp {
        val line = ReadTokens.lineHeight
        val files = content?.attachments.orEmpty()
        return listOf(
            line to conversation,
            line to (act.reminders != null),
            line * DELIVERY_ROOM to inSent(page),
            // An invite with its answers, or a parcel with its number and the mails about it.
            line * 2 to true,
            line * UPDATES_ROOM to grouped,
            line to files.isNotEmpty(),
            ReadTokens.fileRowHeight * files.size + line to (files.size > 1),
            line to (content?.html?.remoteContent == true),
            line to (source.notice != null),
        ).filter { (_, there) -> there }.fold(0.dp) { sum, (height) -> sum + height } * fontScale.coerceAtLeast(1f)
    }
}

/** Lines of room for a failed delivery with the server's reply, and for a grouped parcel's earlier updates. */
private const val DELIVERY_ROOM = 3
private const val UPDATES_ROOM = 3

/** How many messages [row]'s Read view pages through; until the pages load, the row's count says. */
internal fun ReadState.messageCount(row: MailMessage): Int =
    if (loaded) pages.size else row.conversation?.messageCount ?: 1

/**
 * Everything the app knows about the page at [index], a line each on one surface: the message
 * history, that nobody replied, a failed delivery, what the mail is about, its files, and its
 * images. A line opens its room as it comes and closes it as it goes, so the text slides.
 */
@Composable
internal fun ReadLines(
    lines: PageLines,
    index: Int,
    body: PageBody,
    relayImages: RelayImages?,
) {
    val page = lines.state.pages.getOrNull(index) ?: return
    val content = (body as? PageBody.Loaded)?.content
    LineSlot(lines.source.notice) {
        Caption(
            it,
            Modifier.padding(start = PageTokens.textInset, end = PageTokens.textInset, bottom = PageTokens.pageInset),
            heading = false,
        )
    }
    ContextLines {
        LineSlot(index.takeIf { lines.conversation }) { HistoryLine(lines, it) }
        lines.act.reminders?.let { NoReplyLine(page, it, lines.source.today) }
        DeliveryLine(lines, page)
        LineSlot(pageFact(lines, page, index, body)) { FactLine(lines, page, it) }
        LineSlot(pageFiles(lines, page, content)) { FilesLine(lines, page, it) }
        LineSlot(lines.look.imagesLine(page, body, relayImages)) { ImagesLine(it) }
    }
}

/** The [line] for [value], which opens once there is one, and closes with the last one once it is gone. */
@Composable
internal fun <T : Any> LineSlot(
    value: T?,
    line: @Composable (T) -> Unit,
) {
    val kept = remember { Kept(value) }
    val shown = value ?: kept.value
    kept.value = shown
    Collapsible(value != null) { shown?.let { line(it) } }
}

private class Kept<T>(
    var value: T,
)
