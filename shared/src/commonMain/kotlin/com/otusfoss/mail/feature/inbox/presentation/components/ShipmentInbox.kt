package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.tracking.domain.Shipment
import com.otusfoss.mail.core.tracking.domain.mayHaveShipment
import com.otusfoss.mail.feature.inbox.domain.canGroupShipment
import com.otusfoss.mail.feature.inbox.domain.groupShipments
import com.otusfoss.mail.feature.inbox.presentation.RowLook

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
    val candidates =
        remember(messages, look.junk) {
            messages.filter {
                it.canGroupShipment() && it.mayHaveShipment(look.junk[it.location.accountId].orEmpty())
            }
        }
    val shipments =
        candidates.associate { message ->
            val shipment =
                key(message.id, message.sender.address, message.sender.brandDomain, look.trackForwards) {
                    rememberShipment(message, look)
                }
            message.id to shipment
        }
    return remember(messages, shipments, look) {
        ShipmentInbox(messages.groupShipments(shipments), look.copy(inboxShipments = shipments))
    }
}

@Composable
private fun rememberShipment(
    message: MailMessage,
    look: RowLook,
): Shipment? {
    val code = remember(message.subject, message.preview, message.body) { look.previewCode(message) }
    if (code != null) return null
    val preview = remember(message.subject, message.preview, message.body) { look.previewShipment(message, null) }
    val lookup = look.cachedShipment
    return if (lookup != null) {
        val cached = remember(lookup, message.subject) { lookup(message) }
        cached.collectAsState(initial = preview).value
    } else {
        preview
    }
}
