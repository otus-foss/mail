package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.mail.core.messages.domain.MailMessage

/** The one thing [page] is opened for, its [fact], on the card above the bar. */
@Composable
internal fun PageItem(
    lines: PageLines,
    page: MailMessage,
    fact: PageFact,
) {
    when (fact) {
        is PageFact.NotDelivered -> NotDeliveredItem(lines, page, fact.failed)
        is PageFact.Code -> CodeItem(lines, page, fact)
        is PageFact.Invite -> PageInviteItem(lines, page, fact.card)
        is PageFact.Parcel -> ParcelItem(lines, page, fact)
        is PageFact.NoReply -> NoReplyItem(fact.sent, lines.source.today)
        is PageFact.Date -> DateItem(lines, fact)
    }
}

/**
 * What the item is, whatever it says at the moment. A date belongs to the conversation, and a grouped
 * parcel to its row, so both stay as the pages turn.
 */
internal fun PageLines.itemKey(
    page: MailMessage,
    fact: PageFact,
): Any =
    when (fact) {
        is PageFact.Date -> fact.dated
        is PageFact.Parcel -> fact::class to parcelOwner(page)
        else -> fact::class to page.id
    }
