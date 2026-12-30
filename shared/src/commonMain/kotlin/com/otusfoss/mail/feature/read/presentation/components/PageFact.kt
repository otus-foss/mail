package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.mail.read.components.ShipmentUpdate
import com.otusfoss.mail.core.codes.domain.CodeEnd
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.tracking.domain.DeliveryStage
import com.otusfoss.mail.core.tracking.domain.Shipment
import com.otusfoss.mail.feature.read.domain.FailedDelivery
import com.otusfoss.mail.feature.read.presentation.InviteCardState
import com.otusfoss.mail.feature.read.presentation.OpenPart
import com.otusfoss.mail.feature.read.presentation.PageBody
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/**
 * Something a mail is opened for. One that is [settled], such as an answered invitation, needs no more
 * than a word. While its [part] of the card is open, it is the page's item, whatever else there is.
 */
internal sealed interface PageFact {
    val settled: Boolean get() = false
    val part: OpenPart? get() = null

    /** The people a sent mail did not reach. */
    class NotDelivered(
        val failed: List<FailedDelivery>,
    ) : PageFact

    /**
     * A one-time [code], [expired] once the [end] its mail gives has passed. It is [settled] when it was
     * copied, or had expired, before the mail was opened.
     */
    class Code(
        val code: SignInCode,
        val end: CodeEnd?,
        val expired: Boolean,
        override val settled: Boolean,
    ) : PageFact

    /** A calendar invitation, [settled] once answered. */
    class Invite(
        val card: InviteCardState,
        override val part: OpenPart,
    ) : PageFact {
        override val settled: Boolean get() = card.answered
    }

    /**
     * A parcel's [shipment], and its earlier [updates] when the row groups its mails. It is [settled]
     * once it arrived.
     */
    class Parcel(
        val shipment: Shipment,
        val updates: List<ShipmentUpdate>,
        override val part: OpenPart,
    ) : PageFact {
        override val settled: Boolean get() = shipment.stage == DeliveryStage.Delivered
    }

    /** Nobody replied to a mail [sent] a while ago. */
    class NoReply(
        val sent: Instant,
    ) : PageFact

    /** A date the conversation names, as of [today]; an item on its way out keeps the day it showed. */
    class Date(
        val dated: DatedMail,
        val today: LocalDate,
    ) : PageFact
}

/** What a page shows on its card, the [item], and what it only names in its row of words, the [rest]. */
internal class ArrangedFacts(
    val item: PageFact?,
    val rest: List<PageFact>,
)

/** Picks the item of these facts, which come in the order of how much they matter, while [open] is open. */
internal fun List<PageFact>.arranged(open: OpenPart? = null): ArrangedFacts {
    val item = firstOrNull { open != null && it.part == open } ?: firstOrNull { !it.settled }
    return ArrangedFacts(item, filterNot { it === item })
}

/**
 * The facts of [page], at [index], the most important first. The conversation's date shows only on a
 * page that brings no code, invitation, or parcel of its own.
 */
@Composable
internal fun pageFacts(
    lines: PageLines,
    page: MailMessage,
    index: Int,
    body: PageBody,
): List<PageFact> {
    val content = (body as? PageBody.Loaded)?.content
    val own =
        listOfNotNull(
            pageCode(lines, page, content),
            pageInvite(lines, page, content),
            pageParcel(lines, page, index, content),
        )
    val date = pageDate(lines, page, taken = own.isNotEmpty())
    return listOfNotNull(notDelivered(lines, page)) + own + listOfNotNull(noReply(lines, page), date)
}

/** A grouped parcel always has its newest update, whichever of its mails is on screen. */
@Composable
private fun pageParcel(
    lines: PageLines,
    page: MailMessage,
    index: Int,
    content: MessageContent?,
): PageFact.Parcel? {
    val part = OpenPart(lines.parcelOwner(page), OpenPart.Kind.Parcel)
    return when {
        lines.inJunk(page) -> null
        lines.grouped -> groupedParcel(lines, index, content, part)
        else -> content?.shipment?.let { PageFact.Parcel(it, updates = emptyList(), part) }
    }
}

@Composable
private fun groupedParcel(
    lines: PageLines,
    index: Int,
    content: MessageContent?,
    part: OpenPart,
): PageFact.Parcel? {
    val reported = lines.state.parcelShipments()
    val newest = reported.values.firstNotNullOfOrNull { it } ?: content?.shipment ?: return null
    val updates = lines.state.shipmentUpdates(reported, index, lines.source.today, lines.turnTo)
    return PageFact.Parcel(newest, updates, part)
}
