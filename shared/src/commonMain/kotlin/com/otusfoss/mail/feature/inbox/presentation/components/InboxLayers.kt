package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.feature.inbox.presentation.InboxContext
import com.otusfoss.mail.feature.inbox.presentation.InboxState

/**
 * What opens over [page] and its bar: the preview a held row of [rows] opens, the sheets a row
 * opens, which are Move to, for its preview or its Move swipe, which needs [actions], and the date
 * sheet, and the sheet that saves a view from [header].
 */
@Composable
internal fun InboxLayers(
    page: InboxContext,
    state: InboxState,
    header: InboxHeaderActions,
    rows: InboxRows,
    actions: MessageActions?,
    dateFormatter: DateFormatter,
) {
    MailPreview(rows, page, actions, dateFormatter)
    actions?.let { rows.sheets.move.Sheet(it) }
    page.rowLook.dates?.let { rows.sheets.date.Sheet(it) }
    SaveViewLayer(page, state, header)
}
