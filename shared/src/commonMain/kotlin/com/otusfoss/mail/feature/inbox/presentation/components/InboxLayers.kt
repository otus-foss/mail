package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.feature.inbox.presentation.InboxContext

/**
 * The account switcher over [page], grown out of the control panel's [panelHeight], the preview
 * a held row of [rows] opens, and the sheets a row opens: Move to, for its preview or its Move
 * swipe, which needs [actions], and the date sheet.
 */
@Composable
internal fun InboxLayers(
    page: InboxContext,
    panelHeight: Dp,
    overlays: InboxOverlays,
    rows: InboxRows,
    actions: MessageActions?,
    dateFormatter: DateFormatter,
) {
    page.scope?.let {
        InboxAccountSwitcher(it, page.title, overlays.accountsOpen, panelHeight) { overlays.accountsOpen = false }
    }
    MailPreview(rows, page, actions, dateFormatter)
    actions?.let { rows.sheets.move.Sheet(it) }
    page.rowLook.dates?.let { rows.sheets.date.Sheet(it) }
}
