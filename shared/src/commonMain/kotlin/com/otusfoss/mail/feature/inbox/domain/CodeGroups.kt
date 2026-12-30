package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.codes.domain.codeTemplate
import com.otusfoss.mail.core.codes.domain.previewCode
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.MailMessage
import kotlin.time.Duration.Companion.minutes

private data class CodeDelivery(
    val account: String,
    val sender: EmailAddressKey,
    val recipient: EmailAddressKey,
)

/**
 * Look for codes only when the same sender reached the same inbox twice within ten minutes. [codeOf]
 * gives what a list already read of its rows.
 */
internal fun List<MailMessage>.groupRepeatedCodes(
    codeOf: (MailMessage) -> SignInCode? = MailMessage::previewCode,
): List<MailMessage> {
    val groups =
        filter { it.canGroupCode() }
            .groupBy {
                CodeDelivery(
                    it.location.accountId,
                    EmailAddressKey(it.sender.address),
                    EmailAddressKey(it.to.single().address),
                )
            }.values
            .filter { it.size > 1 }
            .flatMap { it.repeatedDeliveries(codeOf) }
    return withLocalGroups(groups, codes = true)
}

private val retryWindow = 10.minutes

private fun List<MailMessage>.repeatedDeliveries(codeOf: (MailMessage) -> SignInCode?): List<List<MailMessage>> {
    val rows = sortedByDescending { it.arrived }
    val nearby =
        rows.filterIndexed { index, row ->
            val time = checkNotNull(row.arrived)
            rows.getOrNull(index - 1)?.arrived?.let { it - time <= retryWindow } == true ||
                rows.getOrNull(index + 1)?.arrived?.let { time - it <= retryWindow } == true
        }
    return nearby
        .groupBy { row -> codeOf(row)?.let(row::codeTemplate) }
        .filterKeys { it != null }
        .values
        .flatMap { it.deliveryWindows() }
}

private fun MailMessage.canGroupCode(): Boolean =
    canGroupLocally() && arrived != null && location.accountId.isNotBlank() &&
        conversation?.reply?.lastIsList != true && !attributes.answered && !attributes.forwarded &&
        !to.singleOrNull()?.address.isNullOrBlank() && cc.isEmpty() && bcc.isEmpty() &&
        !attributes.invite && !attributes.hasAttachment && placedBy == null && returnedLine == null

/** Anchor the window to its newest copy so a series of retries cannot bridge two sign-ins. */
private fun List<MailMessage>.deliveryWindows(): List<List<MailMessage>> {
    val rows = this
    return buildList {
        var first = 0
        while (first < rows.size) {
            val earliest = checkNotNull(rows[first].arrived) - retryWindow
            var end = first + 1
            while (end < rows.size && checkNotNull(rows[end].arrived) >= earliest) end++
            if (end - first > 1) add(rows.subList(first, end))
            first = end
        }
    }
}
