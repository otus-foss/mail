package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.mail.read.components.MailDetail
import com.otusfoss.core.designsystem.mail.read.components.MailFolders
import com.otusfoss.core.designsystem.mail.read.components.MailMarks
import com.otusfoss.core.designsystem.mail.read.components.MailPeople
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.core.designsystem.resources.symbol_flag
import com.otusfoss.core.designsystem.resources.symbol_forward
import com.otusfoss.core.designsystem.resources.symbol_reply
import com.otusfoss.core.designsystem.resources.symbol_verified_user
import com.otusfoss.core.designsystem.shared.people.components.Recipient
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import org.jetbrains.compose.resources.DrawableResource

/**
 * The full record of a message: From with the [fullDate], To, Cc, Bcc, a Reply-to that differs from
 * the sender, every one of its [folders] by full path, and its marks. Only people have a label. It
 * never says which of the user's addresses or accounts received it.
 */
@Composable
internal fun MessageRecord(
    message: MailMessage,
    fullDate: String,
    folders: List<MessageFolder>,
    actions: DetailActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        People("From", listOf(message.sender), actions.onPerson, fullDate)
        People("To", message.to, actions.onPerson)
        People("Cc", message.cc, actions.onPerson)
        People("Bcc", message.bcc, actions.onPerson)
        People("Reply-to", message.otherReplyTo, actions.onPerson)
        if (folders.isNotEmpty()) MailFolders(folders.map(::folderName), actions.onFolders, actions.onAdd)
        val marks = message.marks()
        if (marks.isNotEmpty()) MailMarks(marks)
    }
}

/**
 * What the full stop adds to the record: the address the mail was [deliveredTo] when the message
 * names it nowhere, such as an alias a mailing list wrote to, and the sender's domain when the
 * message passed its check.
 */
@Composable
internal fun DeliveryRecord(
    message: MailMessage,
    deliveredTo: List<String>,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        message.unnamedAddress(deliveredTo)?.let { MailDetail("Sent to", it) }
        message.sender.brandDomain?.let { MailDetail("Verified", it, icon = Res.drawable.symbol_verified_user) }
    }
}

@Composable
private fun People(
    label: String,
    people: List<MailSender>,
    onPerson: ((MailSender) -> Unit)?,
    date: String? = null,
) {
    if (people.isEmpty()) return
    MailPeople(
        label,
        people.map { Recipient(it.shownName, it.chipAvatar, "${it.shownName}, ${it.address}") },
        onPerson?.let { { index -> it(people[index]) } },
        date = date,
    )
}

private val MailMessage.otherReplyTo: List<MailSender>
    get() = replyTo.filterNot { it.address.equals(sender.address, ignoreCase = true) }

/** The first address of [deliveredTo], unless the message is written to one of them. */
internal fun MailMessage.unnamedAddress(deliveredTo: List<String>): String? {
    val named = (to + cc).map { it.address.lowercase() }.toSet()
    return deliveredTo.firstOrNull { it.lowercase() !in named }
}

/** The marks the inbox shows on a row, as a symbol and a word each. */
private fun MailMessage.marks(): List<Pair<DrawableResource, String>> =
    listOfNotNull(
        (Res.drawable.symbol_flag to "Flagged").takeIf { attributes.flagged },
        (Res.drawable.symbol_reply to "Answered").takeIf { attributes.answered },
        (Res.drawable.symbol_forward to "Forwarded").takeIf { attributes.forwarded },
        (Res.drawable.symbol_event to "Invitation").takeIf { attributes.invite },
    )
