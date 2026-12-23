package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.presentation.EditObserver
import com.otusfoss.mail.core.messages.presentation.MailEdit

/**
 * Shows each edit in [rows] of [mailScope] before the server saves it: a row that leaves the list's scope goes,
 * and a changed row changes. Loads keep the edit until it is kept; a rollback undoes it, and puts a
 * row that left back only while the list still shows that scope. A row also goes from the kept lists of
 * the scope it left, whose page may be closed.
 */
internal class FeedEdits(
    private val rows: FeedRows,
    private val mailScope: () -> MailScope,
) : EditObserver {
    private val shown = mutableMapOf<MailEdit, List<LocalChange>>()

    override fun shown(edit: MailEdit) {
        val row = edit.row
        shown[edit] =
            edit.rowIds.mapNotNull { id ->
                when {
                    edit.leaves == mailScope() -> rows.remove(id)
                    edit.leaves != null -> null.also { rows.recent.remove(edit.leaves, id) }
                    row != null -> rows.change(id, row, edit.undo)
                    else -> null
                }
            }
    }

    override fun settled(
        edit: MailEdit,
        kept: Boolean,
    ) {
        val local = shown.remove(edit) ?: return
        local.forEach { if (kept) it.confirm() else it.rollBack() }
    }
}
