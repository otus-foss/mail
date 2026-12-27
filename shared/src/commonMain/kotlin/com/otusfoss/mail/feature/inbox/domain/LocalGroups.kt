package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.FiledEmail
import com.otusfoss.mail.core.messages.domain.MailConversation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFlag
import com.otusfoss.mail.core.messages.domain.ThreadEmail
import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.core.messages.domain.hasFlag
import com.otusfoss.mail.core.messages.domain.isVerified

/** Never fold an existing discussion into a local group on the evidence of just its first email. */
internal fun MailMessage.canGroupLocally(): Boolean =
    location.mailboxRole == MailboxRole.Inbox && emailId.isNotEmpty() && sender.isVerified &&
        !attributes.draft &&
        (conversation == null || (conversation.messageCount == 1 && conversation.members.size <= 1))

/** Each group lists its newest email first, regardless of how the inbox is sorted. */
internal fun List<MailMessage>.withLocalGroups(
    groups: List<List<MailMessage>>,
    codes: Boolean,
): List<MailMessage> {
    if (groups.isEmpty()) return this
    val merged = groups.map { localRow(it, codes) }.associateBy { it.id }
    val grouped = groups.flatten().mapTo(mutableSetOf()) { it.id }
    return mapNotNull { if (it.id in grouped) merged[it.id] else it }
}

private fun localRow(
    rows: List<MailMessage>,
    codes: Boolean,
): MailMessage {
    val pages = rows.map { it.copy(conversation = null) }
    val newest = rows.first()
    val thread =
        MailConversation(
            threadId = newest.conversation?.threadId ?: newest.emailId,
            messageCount = rows.size,
            last = ThreadEmail(newest.sender, newest.to, newest.received),
            senders = rows.map { it.sender }.distinctBy { EmailAddressKey(it.address) },
            answered = rows.any { it.attributes.answered },
            members = rows.map { it.member() },
            emails = rows.map { FiledEmail(it.emailId, it.location.mailboxIds, it.arrived) },
            invite = rows.any { it.attributes.invite },
            shipmentPages = if (codes) emptyList() else pages,
            codePages = if (codes) pages else emptyList(),
        )
    return newest.copy(
        conversation = thread,
        location = newest.location.copy(mailboxIds = rows.flatMap { it.location.mailboxIds }.toSet()),
        attributes =
            newest.attributes.copy(
                unread = rows.any { it.attributes.unread },
                flagged = rows.any { it.attributes.flagged },
                hasAttachment = rows.any { it.attributes.hasAttachment },
            ),
    )
}

private fun MailMessage.member(): ThreadMember =
    conversation?.members?.singleOrNull() ?: ThreadMember(
        emailId,
        location.mailboxIds,
        location.mailboxId,
        MessageFlag.entries.filterTo(mutableSetOf(), ::hasFlag),
        location.mailboxRole,
    )
