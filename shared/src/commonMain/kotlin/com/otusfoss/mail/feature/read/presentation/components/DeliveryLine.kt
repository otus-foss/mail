package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.otusfoss.core.designsystem.mail.read.components.ContextLine
import com.otusfoss.core.designsystem.mail.read.components.ContextLineText
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_error
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.feature.read.domain.FailedDelivery
import com.otusfoss.mail.feature.read.presentation.PageLine

/**
 * The recipients [page] did not reach, read once when it opens and only for mail in Sent; nothing
 * when it reached everyone or the server cannot say. A tap shows the receiving server's reply.
 */
@Composable
internal fun DeliveryLine(
    lines: PageLines,
    page: MailMessage,
) {
    val sent = lines.inSent(page)
    val failed by produceState(emptyList<FailedDelivery>(), page.id, sent) {
        if (sent) {
            value =
                lines.act.deliveries
                    ?.failed(page)
                    .orEmpty()
        }
    }
    LineSlot(failed.ifEmpty { null }) { FailedLine(lines, page, it) }
}

@Composable
private fun FailedLine(
    lines: PageLines,
    page: MailMessage,
    failed: List<FailedDelivery>,
) {
    val reply = failed.first().reply
    val openLines = lines.state.openLines
    val open = openLines.isOpen(page.id, PageLine.Delivery)
    val toggle = { openLines.toggle(page.id, PageLine.Delivery) }
    Column {
        ContextLine(
            Res.drawable.symbol_error,
            failedTitle(page, failed),
            open = open.takeIf { reply != null },
            onClickLabel = if (open) "Hide the server's reply" else "Show the server's reply",
            onClick = toggle.takeIf { reply != null },
        )
        if (reply != null) Collapsible(open) { ContextLineText(reply) }
    }
}

/** "Not delivered to Anna Berg and 2 others". */
internal fun failedTitle(
    page: MailMessage,
    failed: List<FailedDelivery>,
): String {
    val address = failed.first().address
    val name = (page.to + page.cc + page.bcc).firstOrNull { it.address.equals(address, ignoreCase = true) }?.shownName
    val others =
        when (val count = failed.size - 1) {
            0 -> ""
            1 -> " and 1 other"
            else -> " and $count others"
        }
    return "Not delivered to ${name ?: address}$others"
}
