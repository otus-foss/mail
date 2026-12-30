package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.mail.read.components.MailWord
import com.otusfoss.core.designsystem.mail.read.components.ThreadEntry
import com.otusfoss.core.designsystem.mail.read.components.ThreadList
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_forum
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.isOwn
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import com.otusfoss.mail.core.messages.presentation.shortLabel
import com.otusfoss.mail.core.messages.presentation.threadNumber
import com.otusfoss.mail.feature.read.presentation.OpenPart
import com.otusfoss.mail.feature.read.presentation.isOpen
import com.otusfoss.mail.feature.read.presentation.toggle
import kotlinx.datetime.LocalDate

/**
 * How many messages the conversation of [page], at [index], has, under the list a tap opens. Only an older
 * message says which one it is. Null outside a conversation.
 */
internal fun messagesWord(
    lines: PageLines,
    page: MailMessage,
    index: Int,
): MailWord? {
    if (!lines.conversation) return null
    val count = lines.state.messageCount(lines.source.row)
    val place = "${threadNumber(index, count)} of $count"
    val newest = index == 0
    val title = "$count messages"
    val open = lines.state.isOpen(page.id, OpenPart.Kind.Messages)
    return MailWord(
        MessagesKey,
        Res.drawable.symbol_forum,
        if (newest) title else place,
        shorter = listOfNotNull("$count".takeIf { newest }),
        spoken = if (newest) title else "$place messages",
        onClickLabel = if (open) "Hide the messages" else "Show the messages",
        onClick = { lines.state.toggle(page.id, OpenPart.Kind.Messages) },
        pulls = OpenPart(page.id, OpenPart.Kind.Messages).takeUnless { open },
    )
}

/** The conversation's messages with the one at [index] marked. Choosing one turns to it and folds the list. */
@Composable
internal fun PageMessages(
    lines: PageLines,
    index: Int,
) {
    val source = lines.source
    val dates = LocalDateFormatter.current
    ThreadList(
        lines.state.pages.map { threadEntry(it, source.own, source.today, dates) },
        index,
        onSelect = {
            lines.turnTo(it)
            lines.state.open = null
        },
    )
}

/** One message of the list: "You" for the user's own, else the sender, with its date and preview. */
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
