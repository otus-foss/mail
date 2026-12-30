package com.otusfoss.mail.core.settings.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.settings.domain.MailTemplate
import com.otusfoss.mail.core.settings.domain.TemplateStore
import com.otusfoss.mail.core.settings.domain.restoring
import com.otusfoss.mail.core.settings.domain.with
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.core.storage.readSettingAside

/**
 * The templates saved on this device, shared by Write and Settings. A change shows once [store]
 * holds it, and each change says whether it did.
 */
class TemplatesState(
    private val store: DeviceStore<String, String>? = null,
) {
    var templates by mutableStateOf(store?.readSettingAside(TemplateStore.TEMPLATES).orEmpty())
        private set

    /** Adds [template], or replaces the one with its id. */
    fun save(template: MailTemplate): Boolean = keep(templates.with(template))

    /** Deletes the template with [id]; what puts it back where it was, or null when it stayed. */
    fun delete(id: String): (() -> Boolean)? {
        val index = templates.indexOfFirst { it.id == id }
        val template = templates.getOrNull(index)
        if (template == null || !keep(templates - template)) return null
        return { keep(templates.restoring(template, index)) }
    }

    private fun keep(next: List<MailTemplate>): Boolean {
        // A commit replaces the whole store, which may hold templates set aside as unreadable.
        val kept = store == null || store.commit(store.read() + TemplateStore.TEMPLATES.entry(next))
        if (kept) templates = next
        return kept
    }
}
