package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.clockTime
import com.otusfoss.core.dateformat.shortWeekday
import com.otusfoss.core.designsystem.mail.read.components.MailWord
import com.otusfoss.core.designsystem.mail.read.components.ShipmentItem
import com.otusfoss.core.designsystem.mail.read.components.ShipmentUpdate
import com.otusfoss.core.designsystem.mail.read.components.pullsOpen
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.resources.symbol_content_copy
import com.otusfoss.core.designsystem.resources.symbol_local_shipping
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.shortLabel
import com.otusfoss.mail.core.text.presentation.plainTextClip
import com.otusfoss.mail.core.tracking.domain.ArrivalDay
import com.otusfoss.mail.core.tracking.domain.ArrivalEstimate
import com.otusfoss.mail.core.tracking.domain.DeliveryStage
import com.otusfoss.mail.core.tracking.domain.Shipment
import com.otusfoss.mail.core.tracking.domain.previewShipment
import com.otusfoss.mail.core.tracking.presentation.dateLabel
import com.otusfoss.mail.feature.read.presentation.OpenPart
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.ReadState
import com.otusfoss.mail.feature.read.presentation.toggle
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * The parcel [page] is about. A grouped parcel stays open from one of its mails to the next,
 * since the updates in it turn the pages.
 */
@Composable
internal fun ParcelItem(
    lines: PageLines,
    page: MailMessage,
    parcel: PageFact.Parcel,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val shipment = parcel.shipment
    val owner = lines.parcelOwner(page)
    var copied by remember(page.id, shipment.number) { mutableStateOf(false) }
    val copy =
        UiAction(
            if (copied) "Copied" else "Copy tracking number",
            if (copied) Res.drawable.symbol_check else Res.drawable.symbol_content_copy,
        ) {
            scope.launch {
                clipboard.setClipEntry(plainTextClip("Tracking number", shipment.number, sensitive = true))
                copied = true
                lines.act.sayCopied()
            }
        }
    ShipmentItem(
        shipment.stageLabel,
        shipment.number,
        copy,
        track = UiAction("Open tracking") { lines.act.openLink(shipment.url) },
        open = lines.shows(owner, OpenPart.Kind.Parcel),
        onToggle = { lines.state.toggle(owner, OpenPart.Kind.Parcel) },
        modifier = Modifier.pullsOpen(parcel.part.takeIf { lines.state.open != it }),
        estimate = shipment.expectedArrival?.label(LocalDateFormatter.current),
        updates = parcel.updates,
        copied = copied,
    )
}

/**
 * The parcel of [shipment] among the words: when it should arrive while that is still ahead, else where it
 * is. A narrowing cell drops the hours and keeps the day.
 */
internal fun parcelWord(
    key: Any,
    shipment: Shipment,
    dates: DateFormatter,
    today: LocalDate,
    pulls: OpenPart,
    onOpen: () -> Unit,
): MailWord {
    val arrival =
        shipment.expectedArrival?.takeIf { shipment.stage != DeliveryStage.Delivered && !it.isPast(today) }
    val labels = arrival?.shortLabels(dates, today) ?: listOf(shipment.stageLabel)
    val expected = arrival?.let { "expected ${it.label(dates)}" }
    return MailWord(
        key,
        Res.drawable.symbol_local_shipping,
        labels.first(),
        shorter = labels.drop(1),
        spoken = listOfNotNull(shipment.stageLabel, expected).joinToString(", "),
        onClickLabel = "Show the parcel's details",
        onClick = onOpen,
        pulls = pulls,
    )
}

/** Whose parcel is open: the row's when it groups several mails, else [page]'s. */
internal fun PageLines.parcelOwner(page: MailMessage): String = if (grouped) source.row.id else page.id

/** Where the parcel is, or only what it is while no mail said. */
internal val Shipment.stageLabel: String get() = stage?.label ?: "Parcel"

/**
 * What each page of a grouped parcel reports, newest first by page id: its body's shipment once
 * loaded, else what its preview shows, so the card has the newest update before that page loads.
 */
@Composable
internal fun ReadState.parcelShipments(): Map<String, Shipment?> {
    val previews = remember(pages) { pages.associate { it.id to it.previewShipment() } }
    return pages.associate { page -> page.id to (bodyShipment(page) ?: previews[page.id]) }
}

/**
 * A row for each page after the newest, labelled by the stage its mail [reported], else by its
 * subject; the page at [current] reads as shown, and a tap runs [turnTo] with the page's index.
 */
@Composable
internal fun ReadState.shipmentUpdates(
    reported: Map<String, Shipment?>,
    current: Int,
    today: LocalDate,
    turnTo: (Int) -> Unit,
): List<ShipmentUpdate> {
    val dates = LocalDateFormatter.current
    return pages
        .withIndex()
        .drop(1)
        .map { (index, page) ->
            val label = reported[page.id]?.stage?.label ?: page.subject
            ShipmentUpdate(label, dates.shortLabel(page.received, today), index == current) { turnTo(index) }
        }
}

private fun ReadState.bodyShipment(page: MailMessage): Shipment? =
    (bodies.body(page) as? PageBody.Loaded)?.content?.shipment

/** "Tue 20 Oct, 14:00 to 16:00", or only the days while the sender gave no more. */
private fun ArrivalEstimate.label(dates: DateFormatter): String {
    val weekday = if (lastDay == null) day.date?.let { shortWeekday(it.dayOfWeek) } else null
    val date = listOfNotNull(weekday, dateLabel(dates)).joinToString(" ")
    return if (start != null && end != null) "$date, ${clockTime(start)} to ${clockTime(end)}" else date
}

private val DeliveryStage.label: String
    get() =
        when (this) {
            DeliveryStage.Announced -> "Label created"
            DeliveryStage.InTransit -> "In transit"
            DeliveryStage.OutForDelivery -> "Out for delivery"
            DeliveryStage.Delivered -> "Delivered"
        }

/** "Tmrw, 9:00–11:30" and "Tmrw"; only the days while the sender gave no hours, or gave a range of days. */
private fun ArrivalEstimate.shortLabels(
    dates: DateFormatter,
    today: LocalDate,
): List<String> {
    val name =
        when {
            lastDay != null -> dateLabel(dates)
            day.fallsOn(today) -> "Today"
            day.fallsOn(today.plus(1, DateTimeUnit.DAY)) -> "Tmrw"
            else -> dateLabel(dates)
        }
    val hours =
        if (lastDay == null && start != null && end != null) "$name, ${clockTime(start)}–${clockTime(end)}" else null
    return listOfNotNull(hours, name)
}

/** A sender that names no year means the day nearest by. */
private fun ArrivalDay.fallsOn(date: LocalDate): Boolean =
    month == date.month && day == date.day && (year == null || year == date.year)

/** Only a full date can be known to have passed. */
private fun ArrivalEstimate.isPast(today: LocalDate): Boolean = (lastDay ?: day).date?.let { it < today } == true
