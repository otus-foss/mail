package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboard
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.clockTime
import com.otusfoss.core.dateformat.shortWeekday
import com.otusfoss.core.designsystem.mail.read.components.ShipmentProgress
import com.otusfoss.core.designsystem.mail.read.components.ShipmentStrip
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.resources.symbol_content_copy
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.text.presentation.plainTextClip
import com.otusfoss.mail.core.tracking.domain.ArrivalEstimate
import com.otusfoss.mail.core.tracking.domain.DeliveryStage
import com.otusfoss.mail.core.tracking.domain.Shipment
import com.otusfoss.mail.core.tracking.presentation.dateLabel
import kotlinx.coroutines.launch

@Composable
internal fun ReadShipmentStrip(
    pageId: String,
    shipment: Shipment,
    openLink: (String) -> Unit,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember(pageId, shipment.number) { mutableStateOf(false) }
    val copy =
        UiAction(
            if (copied) "Copied" else "Copy tracking number",
            if (copied) Res.drawable.symbol_check else Res.drawable.symbol_content_copy,
        ) {
            scope.launch {
                clipboard.setClipEntry(plainTextClip("Tracking number", shipment.number, sensitive = true))
                copied = true
            }
        }
    val arrival = shipment.expectedArrival
    ShipmentStrip(
        number = shipment.number,
        progress = shipment.stage?.let { ShipmentProgress(it.label, it.ordinal + 1, DeliveryStage.entries.size) },
        copy = copy,
        track = UiAction("Open tracking") { openLink(shipment.url) },
        estimate = arrival?.label(LocalDateFormatter.current),
        weekday =
            arrival
                ?.takeIf { it.lastDay == null }
                ?.day
                ?.date
                ?.let { shortWeekday(it.dayOfWeek) },
    )
}

private fun ArrivalEstimate.label(dates: DateFormatter): String {
    val date = dateLabel(dates)
    return if (start != null && end != null) "$date · ${clockTime(start)}–${clockTime(end)}" else date
}

private val DeliveryStage.label: String
    get() =
        when (this) {
            DeliveryStage.Announced -> "Label created"
            DeliveryStage.InTransit -> "In transit"
            DeliveryStage.OutForDelivery -> "Out for delivery"
            DeliveryStage.Delivered -> "Delivered"
        }
