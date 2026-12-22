package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.feature.inbox.presentation.InboxContext

/**
 * The account switcher over [page], grown out of the control panel's [panelHeight], and the
 * [sheets] a row opens: Move to, which needs [actions], and the date sheet.
 */
@Composable
internal fun InboxLayers(
    page: InboxContext,
    panelHeight: Dp,
    overlays: InboxOverlays,
    sheets: RowSheets,
    actions: MessageActions?,
) {
    page.scope?.let {
        InboxAccountSwitcher(it, page.title, overlays.accountsOpen, panelHeight) { overlays.accountsOpen = false }
    }
    actions?.let { sheets.move.Sheet(it) }
    page.rowLook.dates?.let { sheets.date.Sheet(it) }
}
