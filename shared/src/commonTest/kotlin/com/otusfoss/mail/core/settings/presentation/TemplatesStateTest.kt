package com.otusfoss.mail.core.settings.presentation

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.settings.domain.MailTemplate
import com.otusfoss.mail.core.settings.domain.TemplateStore
import com.otusfoss.mail.core.settings.domain.named
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.core.storage.UNREADABLE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TemplatesStateTest {
    private val hours = template("1", "Opening hours", "We're open\n\n  until noon. ")
    private val quote = template("2", "Quote on its way")
    private val refund = template("3", "Refund")
    private val saved = FullableStore()

    private fun state() = TemplatesState(DeviceStore(saved, TemplateStore))

    private fun filled() = state().apply { listOf(hours, quote, refund).forEach { save(it) } }

    @Test
    fun savedTemplatesAreReadBackInTheOrderTheyWereSaved() {
        filled()
        assertEquals(listOf(hours, quote, refund), state().templates)
    }

    @Test
    fun savingATemplateAgainReplacesItInPlace() {
        val state = filled()
        state.save(quote.copy(name = "Quote"))
        assertEquals(listOf("Opening hours", "Quote", "Refund"), state().templates.map { it.name })
    }

    @Test
    fun aNameIsTakenWithoutRegardToCaseAndOuterSpaces() {
        val templates = filled().templates
        assertEquals(refund, templates.named("  refund "))
        assertNull(templates.named("refund", exceptId = refund.id))
        assertNull(templates.named("Refunds"))
    }

    @Test
    fun theUndoOfADeletePutsTheTemplateBackWhereItWas() {
        val state = filled()
        val undo = state.delete(quote.id)
        assertEquals(listOf(hours, refund), state().templates)
        assertTrue(checkNotNull(undo).invoke())
        assertEquals(listOf(hours, quote, refund), state().templates)
    }

    @Test
    fun aSaveTheDeviceCannotKeepLeavesTheTemplatesAsTheyWere() {
        val state = filled()
        saved.full = true
        assertFalse(state.save(refund.copy(name = "Money back")))
        assertNull(state.delete(hours.id))
        assertEquals(listOf(hours, quote, refund), state.templates)
        saved.full = false
        assertEquals(listOf(hours, quote, refund), state().templates)
    }

    @Test
    fun templatesThatNoLongerReadAreSetAside() {
        saved.saved = mapOf("templates" to "[{\"from a newer\": \"format\"}]")
        val state = state()
        assertEquals(emptyList(), state.templates)
        state.save(hours)
        assertEquals("[{\"from a newer\": \"format\"}]", saved.saved[UNREADABLE])
        assertEquals(listOf(hours), state().templates)
    }

    @Test
    fun thePreviewIsTheTextOnOneLine() {
        assertEquals("We're open until noon.", hours.preview)
    }

    private fun template(
        id: String,
        name: String,
        text: String = name,
    ) = MailTemplate(id, name, "<p>$text</p>", text)

    private class FullableStore : InMemoryStringMapStore() {
        var full = false

        override fun write(values: Map<String, String>) {
            check(!full) { "No space left on device" }
            super.write(values)
        }
    }
}
