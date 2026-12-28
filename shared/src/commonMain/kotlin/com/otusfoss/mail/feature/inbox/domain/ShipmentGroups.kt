package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.FiledEmail
import com.otusfoss.mail.core.messages.domain.MailConversation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFlag
import com.otusfoss.mail.core.messages.domain.ThreadEmail
import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.core.messages.domain.isVerified
import com.otusfoss.mail.core.messages.domain.listedHasFlag
import com.otusfoss.mail.core.messages.domain.moment
import com.otusfoss.mail.core.tracking.domain.Shipment

private data class ParcelKey(
    val login: String,
    val carrier: String,
    val number: String,
    val senderDomain: String?,
)

/** Never fold an existing discussion into a parcel on the evidence of just its first email. */
internal fun MailMessage.canGroupShipment(): Boolean =
    location.mailboxRole == MailboxRole.Inbox && emailId.isNotEmpty() && sender.isVerified &&
        !attributes.draft &&
        (conversation == null || (conversation.messageCount == 1 && conversation.members.size <= 1))

/** Keep the list's sort order and the latest update's subject, even in an oldest-first list. */
internal fun List<MailMessage>.groupShipments(shipments: Map<String, Shipment?>): List<MailMessage> {
    val groups =
        filter { shipments[it.id] != null && it.canGroupShipment() }
            .groupBy { row ->
                val shipment = checkNotNull(shipments[row.id])
                ParcelKey(row.location.accountId, shipment.carrier, shipment.number, shipment.groupingDomain)
            }.values
            .filter { it.size > 1 }
    if (groups.isEmpty()) return this
    val merged = groups.map { it.parcelRow() }.associateBy { it.id }
    val grouped = groups.flatten().mapTo(mutableSetOf()) { it.id }
    return mapNotNull { if (it.id in grouped) merged[it.id] else it }
}

private fun List<MailMessage>.parcelRow(): MailMessage {
    val rows = sortedByDescending { it.moment }
    val newest = rows.first()
    val thread =
        MailConversation(
            threadId = newest.conversation?.threadId ?: newest.emailId,
            messageCount = rows.size,
            last = ThreadEmail(newest.sender, newest.to, newest.received, newest.arrived),
            senders = rows.map { it.sender }.distinctBy { EmailAddressKey(it.address) },
            answered = rows.any { it.attributes.answered },
            members = rows.map { it.member() },
            emails = rows.map { FiledEmail(it.emailId, it.location.mailboxIds, it.arrived) },
            invite = rows.any { it.attributes.invite },
            shipmentPages = rows.map { it.copy(conversation = null) },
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
        MessageFlag.entries.filterTo(mutableSetOf(), ::listedHasFlag),
        location.mailboxRole,
    )
