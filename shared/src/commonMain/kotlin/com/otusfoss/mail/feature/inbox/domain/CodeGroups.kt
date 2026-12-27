package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.codes.domain.previewCode
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.MailMessage
import kotlin.time.Duration.Companion.minutes

private data class CodeDelivery(
    val account: String,
    val sender: EmailAddressKey,
    val recipient: EmailAddressKey,
    val subject: String,
    val preview: String,
)

/** Parse only repeated text. Identical inputs to previewCode always produce the same code. */
internal fun List<MailMessage>.groupRepeatedCodes(): List<MailMessage> {
    val groups =
        filter { it.canGroupCode() }
            .groupBy {
                CodeDelivery(
                    it.location.accountId,
                    EmailAddressKey(it.sender.address),
                    EmailAddressKey(it.to.single().address),
                    it.subject,
                    it.preview.ifBlank { it.body },
                )
            }.values
            .filter { it.size > 1 && it.first().previewCode() != null }
            .flatMap { it.deliveryWindows() }
    return withLocalGroups(groups, codes = true)
}

private fun MailMessage.canGroupCode(): Boolean =
    canGroupLocally() && arrived != null && location.accountId.isNotBlank() &&
        conversation?.reply?.lastIsList != true && !attributes.answered && !attributes.forwarded &&
        !to.singleOrNull()?.address.isNullOrBlank() && cc.isEmpty() && bcc.isEmpty() &&
        !attributes.invite && !attributes.hasAttachment && placedBy == null && returnedLine == null

/** Anchor the window to its newest copy so a series of retries cannot bridge two sign-ins. */
private fun List<MailMessage>.deliveryWindows(): List<List<MailMessage>> {
    val rows = sortedByDescending { it.arrived }
    return buildList {
        var first = 0
        while (first < rows.size) {
            val earliest = checkNotNull(rows[first].arrived) - 10.minutes
            var end = first + 1
            while (end < rows.size && checkNotNull(rows[end].arrived) >= earliest) end++
            if (end - first > 1) add(rows.subList(first, end))
            first = end
        }
    }
}
