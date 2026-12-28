package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.presentation.EditObserver
import com.otusfoss.mail.core.messages.presentation.MailEdit

/**
 * Shows each edit in [rows] of [mailScope] before the server saves it: a row that leaves the list's scope goes,
 * and a changed row changes. Loads keep the edit until it is kept; a rollback undoes it, and puts a
 * row that left back only while the list still shows that scope. A row also goes from the kept lists of
 * the scope it left, whose page may be closed. A list that keeps filed mail changes the row instead,
 * and [onMoved] loads it again once the edit is saved.
 */
internal class FeedEdits(
    private val rows: FeedRows,
    private val onMoved: () -> Unit,
    private val mailScope: () -> MailScope,
) : EditObserver {
    private val shown = mutableMapOf<MailEdit, List<LocalChange>>()

    override fun shown(edit: MailEdit) {
        shown[edit] =
            edit.rowIds.mapNotNull { id ->
                when {
                    edit.takesFrom(mailScope()) -> {
                        rows.remove(id)
                    }

                    edit.leaves == null || edit.leaves == mailScope() -> {
                        edit.row?.let {
                            rows.change(
                                id,
                                it,
                                edit.undo,
                            )
                        }
                    }

                    edit.takesFrom(edit.leaves) -> {
                        LocalChange(onConfirm = {}, onRollBack = rows.recent.remove(edit.leaves, id))
                    }

                    else -> {
                        null
                    }
                }
            }
    }

    override fun settled(
        edit: MailEdit,
        kept: Boolean,
    ) {
        val local = shown.remove(edit) ?: return
        local.forEach { if (kept) it.confirm() else it.rollBack() }
        // The row now shows from wherever the server has the mail.
        if (kept && local.isNotEmpty() && edit.stays()) onMoved()
    }

    override fun reverted(edit: MailEdit) {
        if (edit.stays()) rows.messages = rows.messages.map { if (it.id in edit.rowIds) edit.undo(it) else it }
    }

    /** Whether the edit files a row that this list keeps. */
    private fun MailEdit.stays() = leaves == mailScope() && !takesFrom(mailScope())
}
