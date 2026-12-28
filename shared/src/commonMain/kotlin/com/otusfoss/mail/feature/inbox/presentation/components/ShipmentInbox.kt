package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import com.otusfoss.mail.core.codes.domain.previewCode
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.tracking.domain.Shipment
import com.otusfoss.mail.core.tracking.domain.mayHaveShipment
import com.otusfoss.mail.feature.inbox.domain.canGroupShipment
import com.otusfoss.mail.feature.inbox.domain.groupShipments
import com.otusfoss.mail.feature.inbox.presentation.RowLook
import com.otusfoss.mail.feature.inbox.presentation.ShipmentLookup

internal class ShipmentInbox(
    val messages: List<MailMessage>,
    val look: RowLook,
)

/** Resolve once for both the row shortcut and the conversation, including updates below the fold. */
@Composable
internal fun rememberShipmentInbox(
    messages: List<MailMessage>,
    look: RowLook,
    enabled: Boolean,
): ShipmentInbox {
    if (!enabled) return ShipmentInbox(messages, look)
    val junk = look.junk
    val parcels =
        remember(junk) {
            ParcelCandidates { it.canGroupShipment() && it.mayHaveShipment(junk[it.location.accountId].orEmpty()) }
        }
    val candidates = remember(messages, parcels) { parcels.among(messages) }
    val shipments =
        candidates.associate { message ->
            val shipment =
                key(message.id, look.trackForwards) {
                    rememberShipment(message, look)
                }
            message.id to shipment
        }
    return remember(messages, shipments, look) {
        ShipmentInbox(messages.groupShipments(shipments), look.copy(inboxShipments = shipments))
    }
}

/**
 * Finds the rows that [mayBeParcel] accepts. Asking it searches a row's text for many words, so a row
 * keeps its answer until it changes or leaves the list.
 */
internal class ParcelCandidates(
    private val mayBeParcel: (MailMessage) -> Boolean,
) {
    private var judged = emptyMap<String, JudgedRow>()

    fun among(messages: List<MailMessage>): List<MailMessage> {
        val rows = messages.map { row -> JudgedRow(row, judged[row.id]?.answerFor(row) ?: mayBeParcel(row)) }
        judged = rows.associateBy { it.row.id }
        return rows.filter { it.mayBeParcel }.map { it.row }
    }
}

private class JudgedRow(
    val row: MailMessage,
    val mayBeParcel: Boolean,
) {
    fun answerFor(other: MailMessage): Boolean? = mayBeParcel.takeIf { row == other }
}

@Composable
private fun rememberShipment(
    message: MailMessage,
    look: RowLook,
): Shipment? {
    val code = remember(message.subject, message.preview, message.body, message.hasListId) { message.previewCode() }
    if (code != null) return null
    val preview =
        remember(message.sender, message.subject, message.preview, message.body) {
            look.previewShipment(message, null)
        }
    return rememberCachedShipment(message, preview, look.cachedShipment)
}

@Composable
internal fun rememberCachedShipment(
    message: MailMessage,
    preview: Shipment?,
    lookup: ShipmentLookup?,
): Shipment? {
    if (lookup == null) return preview
    val sample = message.preview.ifBlank { message.body }
    return key(message.id, message.sender.address, message.sender.brandDomain, message.subject, sample, lookup) {
        val cached = remember { lookup(message) }
        cached.collectAsState(initial = preview).value
    }
}
