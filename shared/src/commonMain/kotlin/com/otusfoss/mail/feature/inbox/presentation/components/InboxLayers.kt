package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.feature.inbox.presentation.InboxContext

/**
 * The account switcher over [page], grown out of the control panel's [panelHeight], the preview
 * a held row of [rows] opens, and the Move to sheet its Move or a row's Move swipe opens, which
 * needs [actions].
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
    actions?.let { rows.moveChoice.Sheet(it) }
}
