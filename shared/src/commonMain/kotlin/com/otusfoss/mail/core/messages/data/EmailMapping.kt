package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.mail.EmailAddress
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.isAnswered
import com.otusfoss.mail.core.mail.isDraft
import com.otusfoss.mail.core.mail.isFlagged
import com.otusfoss.mail.core.mail.isForwarded
import com.otusfoss.mail.core.mail.isSeen
import com.otusfoss.mail.core.mail.receivedTime
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.UNNAMED_FILE
import com.otusfoss.mail.core.messages.domain.displayAddress
import com.otusfoss.mail.core.messages.domain.displayLine
import com.otusfoss.mail.core.messages.domain.displayText
import com.otusfoss.mail.core.messages.domain.toReceivedAt
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Maps one Email listed at [place], whose mailboxes it fills in. Ids are prefixed with the account
 * so accounts cannot collide. Names, subjects, and bodies lose hidden characters here, so no screen
 * shows reordered or invisible text. Addresses keep every character ([displayAddress]), so one
 * address never reads as another. The body is the server's preview until the message opens and its
 * body loads.
 */
internal fun EmailObject.toMessage(
    place: MailLocation,
    zone: TimeZone,
    serverSite: String = "",
): MailMessage {
    val accountId = place.accountId
    val shortText = preview.displayText()
    val sender = from?.firstOrNull().toSender(accountId).checked(judgedResults(serverSite), serverSite)
    return MailMessage(
        id = "$accountId/$id",
        sender = sender,
        subject = subject.orEmpty().displayLine(),
        body = shortText,
        received = receivedAt(receivedTime, zone),
        location = place.copy(mailboxIds = mailboxIds.filterValues { it }.keys),
        attributes =
            MailAttributes(
                unread = !isSeen && !isDraft && place.mailboxRole?.holdsUnsent != true,
                attachments = if (hasAttachment) attachments.orEmpty().map { it.displayName() } else emptyList(),
                flagged = isFlagged,
                invite = hasInvite,
                answered = isAnswered,
                forwarded = isForwarded,
                draft = isDraft,
                hasAttachment = hasFile,
            ),
        emailId = id,
        to = to.orEmpty().map { it.toSender(accountId) },
        cc = cc.orEmpty().map { it.toSender(accountId) },
        bcc = bcc.orEmpty().map { it.toSender(accountId) },
        replyTo = replyTo.orEmpty().map { it.toSender(accountId) },
        delivery = delivery(sender),
        messageIds = messageId.orEmpty(),
        references = references.orEmpty(),
        bodyTruncated = shortText.isNotEmpty(),
        preview = shortText,
        hasListId = listId != null,
        arrived = receivedTime,
    )
}

/**
 * The lowercase domain of this email's sender when the user's own server verified it, by
 * [dmarcPassDomain] with [serverSite]; null when it did not, so anyone could have written the
 * address. It needs `from`, the `Authentication-Results` fields and the `Received` lines.
 */
internal fun EmailObject.verifiedDomain(serverSite: String): String? {
    val address =
        from
            ?.firstOrNull()
            ?.email
            .orEmpty()
            .displayAddress()
    // The address has to end in the very domain that passed, as MailSender.isVerified asks.
    return dmarcPassDomain(judgedResults(serverSite), address, serverSite)
        ?.takeIf { address.endsWith("@$it", ignoreCase = true) }
}

/** When an email arrived, as the date and minute in [zone]. */
internal fun receivedAt(
    value: Instant,
    zone: TimeZone,
): ReceivedAt = value.toLocalDateTime(zone).toReceivedAt()

internal val EmailBodyPart.isHtml: Boolean
    get() = type.equals(HTML_TYPE, ignoreCase = true)

/**
 * A blank display name shows the address instead. The name loses hidden characters, and the
 * address shows them as escapes ([displayAddress]).
 */
internal fun EmailAddress?.toSender(accountId: String): MailSender {
    val address = this?.email.orEmpty().displayAddress()
    return MailSender(this?.name?.displayLine()?.ifBlank { null } ?: address, address, accountId)
}

/** A sender read outside a row, as of a contact card, cleaned as a row's is. A missing name stays blank. */
internal fun cleanSender(
    name: String?,
    address: String,
): MailSender = MailSender(name.orEmpty().displayLine(), address.displayAddress())

/** This sender with what the user's own server, at [serverSite], says of its DMARC check. */
private fun MailSender.checked(
    authenticationResults: List<String>?,
    serverSite: String,
) = copy(
    brandDomain = dmarcPassDomain(authenticationResults, address, serverSite),
    failedCheck = dmarcFails(authenticationResults, address, serverSite),
)

private fun EmailBodyPart.displayName(): String = name.orEmpty().displayLine().ifBlank { UNNAMED_FILE }

private const val HTML_TYPE = "text/html"
