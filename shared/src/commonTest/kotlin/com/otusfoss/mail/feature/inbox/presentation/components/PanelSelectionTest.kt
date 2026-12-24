package com.otusfoss.mail.feature.inbox.presentation.components

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.components.MoveChoice
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.presentation.feedMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What the panel beside the list offers for the selected rows. */
class PanelSelectionTest {
    private val invoice = feedMessage("invoice")
    private val lunch = feedMessage("lunch")
    private val listed = ListedMail(listOf(invoice, lunch), InboxFilters(), category = null)
    private var picked = emptyList<MailMessage>()

    private fun rows(selected: List<MailMessage>) =
        InboxRows(
            opened = null,
            selected = selected,
            previewed = null,
            gestures = RowGestures(null, selected, { _, _ -> }, {}, {}, PreviewHold()) {},
            sheets = RowSheets(MoveChoice {}, DateChoice()),
            selectAll = { picked = it },
            close = {},
        )

    /** Archive and Delete act on the selection, so mail a search hides must not be in it. */
    @Test
    fun selectAllPicksOnlyWhatTheSearchShows() {
        checkNotNull(rows(listOf(invoice)).panelSelection(listed, InboxSearch("invoice"))).onSelectAll()
        assertEquals(listOf("invoice"), picked.map { it.id })

        checkNotNull(rows(listOf(invoice)).panelSelection(listed, InboxSearch())).onSelectAll()
        assertEquals(listOf("invoice", "lunch"), picked.map { it.id })
    }

    @Test
    fun nothingSelectedOffersNothing() = assertNull(rows(emptyList()).panelSelection(listed, InboxSearch()))
}
