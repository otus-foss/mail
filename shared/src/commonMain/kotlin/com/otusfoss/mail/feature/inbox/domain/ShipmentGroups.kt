package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.tracking.domain.Shipment

private data class ParcelKey(
    val login: String,
    val carrier: String,
    val number: String,
    val senderDomain: String?,
)

/** Keep the list's sort order and the latest update's subject, even in an oldest-first list. */
internal fun List<MailMessage>.groupShipments(shipments: Map<String, Shipment?>): List<MailMessage> {
    val groups =
        filter { shipments[it.id] != null && it.canGroupLocally() }
            .groupBy { row ->
                val shipment = checkNotNull(shipments[row.id])
                ParcelKey(row.location.accountId, shipment.carrier, shipment.number, shipment.groupingDomain)
            }.values
            .filter { it.size > 1 }
            .map { group -> group.sortedByDescending { it.received.date + it.received.time } }
    return withLocalGroups(groups, codes = false)
}
