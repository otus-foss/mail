package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.mail.read.components.MailWord
import com.otusfoss.core.designsystem.mail.read.components.ThreadEntry
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_forum
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.isOwn
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import com.otusfoss.mail.core.messages.presentation.shortLabel
import com.otusfoss.mail.core.messages.presentation.threadNumber
import com.otusfoss.mail.feature.read.presentation.GrownReadLine
import kotlinx.datetime.LocalDate

/**
 * How many messages the conversation has, over the list a tap grows. Only an older message says
 * which one it is, while screen readers hear the sender, the place, and the date of every one.
 * Null outside a conversation.
 */
internal fun messagesWord(
    lines: PageLines,
    index: Int,
    grow: LineGrow,
    dates: DateFormatter,
): MailWord? {
    if (!lines.conversation) return null
    val count = lines.state.messageCount(lines.source.row)
    val place = "${threadNumber(index, count)} of $count"
    val newest = index == 0
    val source = lines.source
    val shown = threadEntry(lines.state.pages[index], source.own, source.today, dates)
    return MailWord(
        MessagesKey,
        Res.drawable.symbol_forum,
        if (newest) messagesTitle(count) else place,
        short = if (newest) "$count" else null,
        spoken = "${shown.name}, message $place, ${shown.date}",
        onClickLabel = "Show the messages",
        onClick = { grow.open(GrownReadLine.Kind.History) },
    )
}

/** What the list of a conversation's [count] messages is called. */
internal fun messagesTitle(count: Int): String = "$count messages"

/** One message of the grown list: "You" for the user's own, else the sender, with its date and preview. */
internal fun threadEntry(
    page: MailMessage,
    own: OwnAddresses,
    today: LocalDate,
    dates: DateFormatter,
): ThreadEntry {
    val name = if (page.isOwn(own, page.sender)) "You" else page.sender.shownName
    return ThreadEntry(
        name,
        page.sender.chipAvatar,
        dates.shortLabel(page.received, today),
        page.preview.ifBlank { page.body },
    )
}

private data object MessagesKey
