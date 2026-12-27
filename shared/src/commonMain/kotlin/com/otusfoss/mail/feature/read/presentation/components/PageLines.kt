package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.otusfoss.core.designsystem.mail.read.components.MailCard
import com.otusfoss.core.designsystem.mail.read.components.MailWords
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.content.ReadTokens
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing
import com.otusfoss.core.designsystem.theme.typography.TypeScale
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.inJunk
import com.otusfoss.mail.core.messages.presentation.components.LineSlot
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.PageLine
import com.otusfoss.mail.feature.read.presentation.ReadState
import kotlinx.datetime.LocalDate

/**
 * What the item and the words above a page's text show: the [row] the list shows, every folder of its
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
    /** Whether the row groups a parcel's mails, which the parcel lists in place of the history. */
    val grouped: Boolean get() = source.row.shipmentPages.isNotEmpty()

    /** Whether the pages are messages of one conversation, which a word counts. */
    val conversation: Boolean get() = !grouped && state.messageCount(source.row) > 1

    fun inJunk(page: MailMessage): Boolean =
        page.location.mailboxRole == MailboxRole.Junk || inJunk(page.location.mailboxIds, source.folders)

    fun inSent(page: MailMessage): Boolean =
        page.location.mailboxIds.any { source.folders[it]?.role == MailboxRole.Sent }

    /**
     * The most room the item and the words of a page with [content] can take, with everything there and
     * open. The text gets it from the start, since an HTML page loads again for more.
     */
    fun room(
        page: MailMessage,
        content: MessageContent?,
        fontScale: Float,
    ): Dp {
        val line = ReadTokens.lineHeight
        val files = content?.attachments.orEmpty().size
        val text =
            listOf(
                // The item, with an invite's answers or a parcel's number under it.
                ReadTokens.itemHeight + line * 2 to true,
                line * REPLY_ROOM to inSent(page),
                line * UPDATES_ROOM to grouped,
                line * WORD_ROWS to true,
                line * CUT_ROWS to (content?.html?.truncated == true),
                ReadTokens.fileRowHeight * files + ReadTokens.saveAllHeight to (files > 1),
            ).filter { (_, there) -> there }.fold(0.dp) { sum, (height) -> sum + height }
        return text * fontScale.coerceAtLeast(1f) + ReadTokens.itemMargin + ReadTokens.textGapUnderCard
    }
}

/** Lines of room for a server's reply about a failed delivery, and for a grouped parcel's earlier updates. */
private const val REPLY_ROOM = 2
private const val UPDATES_ROOM = 3

/** Large text and narrow screens wrap the row of words. */
private const val WORD_ROWS = 2

/** So does the note over a cut-off message. */
private const val CUT_ROWS = 2

/** How many messages [row]'s Read view pages through; until the pages load, the row's count says. */
internal fun ReadState.messageCount(row: MailMessage): Int =
    if (loaded) pages.size else row.conversation?.messageCount ?: 1

/**
 * What the app knows about the page at [index]: the one item it is opened for, on a card, then a row
 * of words for the rest, then the files a word opened. Each opens its room as it comes and closes it
 * as it goes, so the text slides.
 */
@Composable
internal fun ReadLines(
    lines: PageLines,
    index: Int,
    body: PageBody,
    relayImages: RelayImages?,
) {
    val page = lines.state.pages.getOrNull(index) ?: return
    val facts = pageFacts(lines, page, index, body).arranged()
    val grow = rememberGrow(lines.state, gap = Spacing.s)
    val words = pageWords(lines, page, index, body, facts.rest, relayImages, grow)
    val files = pageFiles(lines, page, (body as? PageBody.Loaded)?.content)
    LineSlot(facts.item) { MailCard(cardSides.padding(top = ReadTokens.itemMargin)) { PageItem(lines, page, it) } }
    LineSlot(words.ifEmpty { null }) { MailWords(it, grow.modifier) }
    FilesCard(lines, page, files, PageLine.Files, cardSides)
    // Plain text says this at its end; HTML cannot carry it, since its own styles could hide it.
    val cut = (body as? PageBody.Loaded)?.content?.html?.truncated == true
    LineSlot(CUT_NOTE.takeIf { cut }) { CutNote(it) }
    TextGap(underWords = !cut && words.isNotEmpty() && !lines.showsFiles(page, files, PageLine.Files))
}

@Composable
private fun CutNote(note: String) =
    Text(
        note,
        Modifier.padding(start = textSide, top = Spacing.s, end = textSide),
        color = OtusColors.text2,
        fontSize = TypeScale.label,
    )

/** The space to the mail's text, less under the row of words, whose tap areas have air of their own. */
@Composable
private fun TextGap(underWords: Boolean) {
    val gap by animateDpAsState(
        if (underWords) ReadTokens.textGapUnderWords else ReadTokens.textGapUnderCard,
        motionTween(),
        label = "Text gap",
    )
    Spacer(Modifier.height(gap))
}

/** The margins of a card on the page. */
internal val cardSides: Modifier = Modifier.padding(horizontal = ReadTokens.itemMargin)
