package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.settings.domain.MailTemplate
import com.otusfoss.mail.core.settings.domain.TemplateStore
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.core.storage.DeviceStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TemplateEditorStateTest {
    private val hours = MailTemplate("1", "Opening hours", "<p>We're open until noon.</p>", "We're open until noon.")
    private val templates =
        TemplatesState(DeviceStore(InMemoryStringMapStore(), TemplateStore)).apply { save(hours) }

    @Test
    fun emptiedTextKeepsTheTextTheTemplateHad() {
        val editor = TemplateEditorState(templates, hours.id)
        editor.text.setHtml("")
        assertTrue(editor.save())
        editor.close()
        assertEquals(listOf(hours), templates.templates)
    }

    @Test
    fun aNewNameIsKeptWhileTheTextIsEmpty() {
        val editor = TemplateEditorState(templates, hours.id)
        editor.text.setHtml("")
        editor.name = "Hours"
        assertTrue(editor.save())
        assertEquals(listOf(hours.copy(name = "Hours")), templates.templates)
    }
}
