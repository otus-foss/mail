package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.otusfoss.core.designsystem.mail.read.components.MailItem
import com.otusfoss.core.designsystem.mail.read.components.MailItemText
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_error
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.presentation.components.firstName
import com.otusfoss.mail.feature.read.domain.FailedDelivery
import com.otusfoss.mail.feature.read.presentation.PageLine

/** The people [page] did not reach, when the user sent it and the server knows; else null. */
@Composable
internal fun notDelivered(
    lines: PageLines,
    page: MailMessage,
): PageFact.NotDelivered? {
    val sent = lines.inSent(page)
    val failed by produceState(emptyList<FailedDelivery>(), page.id, sent) {
        if (sent) {
            value =
                lines.act.deliveries
                    ?.failed(page)
                    .orEmpty()
        }
    }
    return failed.ifEmpty { null }?.let(PageFact::NotDelivered)
}

/** Whom the mail did not reach and why, over the first server's whole reply. */
@Composable
internal fun NotDeliveredItem(
    lines: PageLines,
    page: MailMessage,
    failed: List<FailedDelivery>,
) {
    val reply = failed.first().reply
    val openLines = lines.state.openLines
    val open = openLines.isOpen(page.id, PageLine.Delivery)
    val toggle = { openLines.toggle(page.id, PageLine.Delivery) }
    Column {
        MailItem(
            Res.drawable.symbol_error,
            failedTitle(page, failed),
            detail = failed.singleOrNull()?.reply?.let(::shortReason),
            open = open.takeIf { reply != null },
            onClickLabel = if (open) "Hide the server's reply" else "Show the server's reply",
            onClick = toggle.takeIf { reply != null },
        )
        if (reply != null) Collapsible(open) { MailItemText(reply) }
    }
}

/** What a server's [reply] says in words: "552 5.2.2 Mailbox full" gives "Mailbox full". */
internal fun shortReason(reply: String): String? =
    reply
        .lineSequence()
        .map { it.replace(REPLY_CODES, "").trim() }
        .firstOrNull { it.isNotEmpty() }

/** The reply code of RFC 5321 and the status code of RFC 3463 a line of a reply starts with. */
private val REPLY_CODES = Regex("""^\s*\d{3}(?:[ -]\d\.\d{1,3}\.\d{1,3})?(?:[ -]|$)""")

/** "Not delivered to Anna Berg", or "Not delivered to Anna and 2 others". */
internal fun failedTitle(
    page: MailMessage,
    failed: List<FailedDelivery>,
): String {
    val address = failed.first().address
    val person = (page.to + page.cc + page.bcc).firstOrNull { it.address.equals(address, ignoreCase = true) }
    val name = if (failed.size == 1) person?.shownName else person?.firstName
    val others =
        when (val count = failed.size - 1) {
            0 -> ""
            1 -> " and 1 other"
            else -> " and $count others"
        }
    return "Not delivered to ${name ?: address}$others"
}
