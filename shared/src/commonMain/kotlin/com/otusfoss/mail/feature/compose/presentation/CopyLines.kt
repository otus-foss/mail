package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Which lines of people the draft of [state] shows besides To: at first those that hold people or text.
 * Adding or removing one opens the lines.
 */
internal class CopyLines(
    private val state: ComposeState,
) {
    var shown by mutableStateOf(RecipientField.entries.filter(::holds).toSet())
        private set

    private fun holds(field: RecipientField): Boolean =
        state.draft.recipients(field).isNotEmpty() ||
            state.recipients.typed
                .getValue(field)
                .isNotEmpty()

    fun show(field: RecipientField) = open(shown + field)

    /** Shows [field], or hides it and drops its people from the draft. */
    fun toggle(field: RecipientField) {
        if (field !in shown) return show(field)
        state.recipients.clear(field)
        open(shown - field)
    }

    private fun open(lines: Set<RecipientField>) {
        shown = lines
        state.focus.open = true
    }
}
