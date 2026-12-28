package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.messages.domain.MailSender

/**
 * Which lines of people the draft of [state] shows besides To: at first those that hold people or text.
 * Adding or removing one opens the lines.
 */
internal class CopyLines(
    private val state: ComposeState,
) {
    var shown by mutableStateOf(RecipientField.entries.filter(::holds).toSet())
        private set

    // The From address whose Bcc opened the line, which closes again once another one has taken it back.
    private var openedBy: MailSender? = null

    /** Opens the Bcc line while it holds somebody, so they show before Send. */
    fun followBcc() {
        val from = state.draft.from
        val held = holds(RecipientField.Bcc)
        if (held && RecipientField.Bcc !in shown) {
            shown += RecipientField.Bcc
            openedBy = from
        } else if (!held && openedBy != null && openedBy != from) {
            shown -= RecipientField.Bcc
            openedBy = null
        }
    }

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
