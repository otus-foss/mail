package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.otusfoss.core.avatar.ui.presentation.toChipAvatar
import com.otusfoss.core.designsystem.mail.inbox.components.CompactContentRow
import com.otusfoss.core.designsystem.mail.inbox.components.CompactRowText
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.resources.symbol_content_copy
import com.otusfoss.core.designsystem.resources.symbol_local_shipping
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.people.components.PersonBadge
import com.otusfoss.core.designsystem.shared.people.elements.BadgedAvatar
import com.otusfoss.core.designsystem.shared.rows.components.EntryNeighbors
import com.otusfoss.core.designsystem.shared.rows.components.RowSelection
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.codes.presentation.components.offers
import com.otusfoss.mail.core.codes.presentation.components.rememberCodeCopy
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.pictured
import com.otusfoss.mail.core.messages.presentation.components.SenderAvatar
import com.otusfoss.mail.core.text.presentation.openLink
import com.otusfoss.mail.core.tracking.domain.Shipment
import com.otusfoss.mail.core.tracking.presentation.dateLabel
import com.otusfoss.mail.feature.inbox.presentation.ConversationRowModel
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

/**
 * One conversation in a list, drawn from its prepared [model]. A selected row shows a check in
 * place of the sender's avatar and its badge; a null [selection] means the list is not selecting.
 * [neighbors] rounds the card less where other rows touch it. A row with a one-time code ends its
 * second line with the code as a quick use; a tap copies it, says "Copied" for a moment, and runs
 * [onCodeCopied]. Once the code has ended the row shows what it shows for other mail. A shipping
 * notice can use the same spot to open tracking. Else a date the mail names takes it, and a tap
 * runs [onDate]; while the list is selecting it selects, as the rest of the row does. Holding the
 * row does what [hold] says.
 */
@Composable
fun ConversationRow(
    message: MailMessage,
    model: ConversationRowModel,
    modifier: Modifier = Modifier,
    selection: RowSelection? = null,
    neighbors: EntryNeighbors = EntryNeighbors(),
    hold: RowHold? = null,
    onCodeCopied: () -> Unit = {},
    onDate: (DatedMail) -> Unit = {},
    onClick: () -> Unit,
) {
    val copyCode = rememberCodeCopy()
    var copied by remember(message.id) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        delay(COPIED_SHOWN)
        copied = false
    }
    val shipment = rememberCachedShipment(message, model.shipment, model.cachedShipment)
    val codeAction =
        model.code?.let { code ->
            val offered = model.codeEnds.offers(message, code)
            val copy = {
                copyCode(code)
                copied = true
                onCodeCopied()
            }
            // "Copied" stays for its moment, also when the code ends meanwhile.
            when {
                copied -> UiAction(COPIED, Res.drawable.symbol_check) {}
                offered -> UiAction(code.shown, Res.drawable.symbol_content_copy, onClick = copy)
                else -> null
            }
        }
    // A code or a parcel takes the place of the row's marks. A date keeps them.
    val unmarked = model.text.copy(marks = emptyList())
    val pill = rememberRowDatePill(message, model.dates)
    val text =
        when {
            codeAction != null -> unmarked.copy(quickUse = codeAction)
            shipment != null -> unmarked.withTracking(shipment)
            pill != null -> model.text.withDate(pill) { if (selection == null) onDate(pill.dated) else onClick() }
            else -> model.text
        }
    CompactContentRow(
        text = text,
        read = model.read,
        onClick = onClick,
        modifier = modifier.selectAction(hold?.onSelect),
        selection = selection,
        neighbors = neighbors,
        size = model.size,
        onLongClick = hold?.onHold,
        onLongClickLabel = hold?.label,
    ) {
        BadgedAvatar(model.badge?.let { badge -> { PersonBadge(badge.toChipAvatar()) } }) {
            SenderAvatar(message.pictured, size = model.size.avatarSize)
        }
    }
}

/** Offers [onSelect] to screen readers, for a row whose hold does something else. */
private fun Modifier.selectAction(onSelect: (() -> Unit)?): Modifier =
    if (onSelect == null) {
        this
    } else {
        semantics {
            customActions =
                listOf(
                    CustomAccessibilityAction(SELECT) {
                        onSelect()
                        true
                    },
                )
        }
    }

@Composable
private fun CompactRowText.withTracking(shipment: Shipment): CompactRowText {
    val handler = LocalUriHandler.current
    val estimate = shipment.expectedArrival?.dateLabel(LocalDateFormatter.current)
    return copy(
        quickUse =
            UiAction(estimate ?: "Track", Res.drawable.symbol_local_shipping) {
                openLink(handler::openUri, shipment.url)
            },
        quickUseDescription = if (estimate == null) "Track package" else "Track package, expected $estimate",
    )
}

/** How long the quick use says "Copied" before it shows the code again. */
private val COPIED_SHOWN = 2.seconds
private const val COPIED = "Copied"
