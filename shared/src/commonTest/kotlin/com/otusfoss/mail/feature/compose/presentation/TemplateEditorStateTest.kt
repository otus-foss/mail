package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.core.storage.KeyLife
import com.otusfoss.core.storage.MarkingTextCipher
import com.otusfoss.core.storage.SealedMapStore
import com.otusfoss.mail.core.settings.domain.MailTemplate
import com.otusfoss.mail.core.settings.domain.TemplateStore
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.core.storage.DeviceStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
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
    fun undoOfADeleteRightAfterAnEditBringsBackTheEdit() {
        val editor = TemplateEditorState(templates, hours.id)
        editor.text.setHtml("<p>We're open until midnight.</p>")
        val undo = assertNotNull(editor.delete())
        editor.close()
        assertTrue(undo())
        assertEquals(listOf("We're open until midnight."), templates.templates.map { it.text })
    }

    @Test
    fun aNewNameIsKeptWhileTheTextIsEmpty() {
        val editor = TemplateEditorState(templates, hours.id)
        editor.text.setHtml("")
        editor.name = "Hours"
        assertTrue(editor.save())
        assertEquals(listOf(hours.copy(name = "Hours")), templates.templates)
    }

    @Test
    fun theFirstBackStaysWhileTheDeviceCanOnlyKeepTheTextInMemory() {
        // The device's key did not answer at launch, so nothing sealed now can be read later.
        val sealed =
            SealedMapStore(InMemoryStringMapStore(), MarkingTextCipher(KeyLife.ProcessOnly), TemplateStore.name)
        val unkept = TemplatesState(DeviceStore(sealed, TemplateStore))
        val editor = TemplateEditorState(unkept, "2", name = "Refund", html = "<p>It is on its way.</p>")

        assertFalse(editor.leave())

        assertEquals(TEMPLATE_NOT_SAVED, editor.problem)
        assertEquals("It is on its way.", editor.text.text)
        assertEquals(emptyList(), unkept.templates)
    }
}
