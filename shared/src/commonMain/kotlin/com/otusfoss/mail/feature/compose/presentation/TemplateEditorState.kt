package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.otusfoss.core.designsystem.mail.compose.elements.RichText
import com.otusfoss.mail.core.settings.domain.MailTemplate
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop

private const val SAVE_DELAY_MILLIS = 1_000L

/**
 * The template with [id] as the user edits it, or a new one while [templates] has none with that
 * id. Like a signature, it saves a pause after the last edit and as the page closes. A blank or
 * taken name is not saved: the template keeps the name it had, and a new one waits for a name.
 * Emptied text is not saved either: the template keeps the text it had.
 */
class TemplateEditorState(
    private val templates: TemplatesState,
    private val id: String,
    name: String? = null,
    html: String? = null,
) {
    private val opened = templates.templates.firstOrNull { it.id == id }

    var name by mutableStateOf(name ?: opened?.name.orEmpty())

    val text = RichText(html ?: opened?.html.orEmpty())

    private var failed by mutableStateOf(false)
    private var deleted = false
    private var heldBack = false

    private val stored: MailTemplate?
        get() = templates.templates.firstOrNull { it.id == id }

    /** Whether there is a template to delete. */
    val isStored: Boolean get() = stored != null

    private val nameProblem: String?
        get() = templates.templates.nameProblem(name, id)

    /** Whether the name keeps the template from being saved as it is. */
    val needsName: Boolean get() = nameProblem != null

    /** The line under Name, if any. */
    val problem: String?
        get() = nameProblem?.ifEmpty { null } ?: TEMPLATE_NOT_SAVED.takeIf { failed }

    /** Whether the save button has something to keep. */
    val canSave: Boolean get() = !needsName && text.text.isNotBlank()

    /** Saves every edit after a pause. Runs until cancelled. */
    suspend fun follow() {
        snapshotFlow { name to text.html }
            .drop(1)
            .collectLatest {
                delay(SAVE_DELAY_MILLIS)
                save()
            }
    }

    /** Keeps what is written; false when it could not be, for want of a name or of room. */
    fun save(): Boolean {
        if (deleted) return true
        val before = stored
        // A blank or taken name keeps the old one, and a new template needs a name and text.
        val usable = !needsName && (before != null || text.text.isNotBlank())
        val keptName = if (usable) name.trim() else before?.name
        val next =
            keptName?.let {
                if (before != null && text.text.isBlank()) {
                    before.copy(name = it)
                } else {
                    MailTemplate(id, it, text.htmlWithoutImages, text.text)
                }
            }
        return if (next == null) text.text.isBlank() else keep(next)
    }

    private fun keep(next: MailTemplate): Boolean {
        if (next == stored) return true
        val kept = templates.save(next)
        failed = !kept
        return kept
    }

    /** Saves, and says whether to leave: once, the page stays rather than lose what is written. */
    fun leave(): Boolean {
        val wasHeldBack = heldBack
        heldBack = !save()
        return !heldBack || wasHeldBack
    }

    /** Deletes the template; what puts it back, or null when it stayed. */
    fun delete(): (() -> Boolean)? {
        // So Undo brings back what the page shows, not what the last pause saved.
        save()
        val undo = templates.delete(id)
        deleted = undo != null
        failed = undo == null
        return undo
    }

    fun close() {
        save()
    }

    companion object {
        /** Keeps what is written while the screen is recreated, also what cannot be saved yet. */
        fun saver(
            templates: TemplatesState,
            id: String,
        ): Saver<TemplateEditorState, Any> =
            listSaver(
                save = { listOf(it.name, it.text.html) },
                restore = { (name, html) -> TemplateEditorState(templates, id, name, html) },
            )
    }
}
