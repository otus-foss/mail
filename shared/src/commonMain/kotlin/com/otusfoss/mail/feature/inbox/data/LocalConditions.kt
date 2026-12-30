package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.RecipientField
import com.otusfoss.mail.core.messages.domain.TypeFacet
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.bounds
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Instant

/**
 * The check a cached row of a mailbox's unfiltered list must pass to show for [query] before the
 * server answers, the device's side of [emailConditions] for [loginId]. Null when a choice needs
 * what the device does not keep: a size, a Bcc recipient, or the Sent mail Awaiting reply adds.
 * The server's answer replaces these rows, so a match it finds and the device cannot
 * tell, such as a recipient's name, arrives with it. Choices only loaded threads can tell are
 * left to [InboxFilters.keepsLoaded], as for the server's rows.
 */
internal fun localCheck(
    query: MailQuery,
    loginId: String,
    now: Instant,
    zone: TimeZone,
): ((ListedRow) -> Boolean)? {
    val filters = query.filters
    val recipients = recipientAddresses(query, loginId)?.map { EmailAddressKey(it) }?.toSet()
    if (!filters.checkedOnDevice(recipients != null)) return null
    val dates = filters.date.bounds(now, zone)
    val from = filters.fromAddresses.map { EmailAddressKey(it) }.toSet()
    val readLater = query.readLaterIds[loginId]
    val newsletters = TypeFacet.Newsletters in filters.types
    return { row ->
        val message = row.message
        (!newsletters || row.fromList) &&
            filters.status.keeps(message) &&
            filters.quick.all { it.keeps(message, readLater) } &&
            (from.isEmpty() || message.senderAddresses.any { it in from }) &&
            (recipients == null || message.recipientAddresses(filters.recipientFields).any { it in recipients }) &&
            dates.after?.let { row.receivedAt >= it } != false &&
            dates.before?.let { row.receivedAt < it } != false
    }
}

/**
 * These shown rows that [query] keeps, told from the rows alone, so a filter shows its first rows
 * without reading the device's copy. Null when a choice needs more than a row says, as for
 * [localCheck], or is Newsletters, whose list headers a row leaves out.
 */
internal fun List<MailMessage>.narrowedTo(
    query: MailQuery,
    now: Instant,
    zone: TimeZone,
): List<MailMessage>? {
    val checks =
        map { it.location.accountId }
            .distinct()
            .filter(query::reads)
            .associateWith { localCheck(query, it, now, zone) }
    if (TypeFacet.Newsletters in query.filters.types || checks.values.any { it == null }) return null
    return filter { message ->
        val folders = query.folderIds[message.location.accountId]
        checks[message.location.accountId]?.invoke(ListedRow(message, message.received.instant(zone))) == true &&
            (folders == null || message.location.mailboxIds.any { it in folders }) &&
            query.filters.keepsLoaded(message)
    }
}

/** The minute it names in [zone]; date filters start and end at midnight, so its seconds do not matter. */
private fun ReceivedAt.instant(zone: TimeZone): Instant = LocalDateTime.parse("${date}T$time").toInstant(zone)

private fun InboxFilters.checkedOnDevice(byRecipient: Boolean): Boolean =
    size.minBytes == null &&
        !has(QuickFacet.AwaitingReply) &&
        !(byRecipient && RecipientField.Bcc in recipientFields)

private fun ReadStatus.keeps(message: MailMessage): Boolean =
    when (this) {
        ReadStatus.All -> true
        ReadStatus.Unread -> message.attributes.unread
        ReadStatus.Read -> !message.attributes.unread
    }

private fun QuickFacet.keeps(
    message: MailMessage,
    readLater: String?,
): Boolean =
    when (this) {
        QuickFacet.Flagged -> message.attributes.flagged
        QuickFacet.ReadLater -> readLater != null && readLater in message.location.mailboxIds
        QuickFacet.Attachments -> message.attributes.hasAttachment
        QuickFacet.Forwarded -> message.attributes.forwarded
        QuickFacet.NeedsMyReply, QuickFacet.AwaitingReply, QuickFacet.Conversations -> true
    }

private val MailMessage.senderAddresses: List<EmailAddressKey>
    get() = (listOf(sender) + conversation?.senders.orEmpty()).map { EmailAddressKey(it.address) }

private fun MailMessage.recipientAddresses(fields: Set<RecipientField>): List<EmailAddressKey> =
    fields
        .flatMap { field ->
            when (field) {
                RecipientField.To -> to
                RecipientField.Cc -> cc
                RecipientField.Bcc -> emptyList()
            }
        }.map { EmailAddressKey(it.address) }
