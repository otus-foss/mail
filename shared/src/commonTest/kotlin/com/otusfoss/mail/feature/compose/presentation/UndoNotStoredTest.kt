package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.SendTime
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.compose.domain.OutboxStore
import com.otusfoss.mail.testing.OutgoingMailFixture
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
internal class UndoNotStoredTest : OutgoingMailFixture() {
    private val store = FullableStore()

    @Test
    fun anUndoThatCannotBeStoredSaysSoAndTheMessageStillGoes() =
        runTest {
            undoWhileFull()
            advanceTimeBy(HOLD + 1)
            runCurrent()

            assertTrue(opened.isEmpty(), "A draft that opened would read as stopped")
            assertEquals(listOf<SendTime>(SendTime.Now), runs)
        }

    @Test
    fun retryTakesTheMessageBackOnceTheUndoCanBeStored() =
        runTest {
            undoWhileFull()
            store.full = false
            assertNotNull(toasts.messages.last().action).onClick()
            advanceTimeBy(HOLD * 2)

            assertEquals(listOf<ComposeRequest>(message.reopen), opened)
            assertTrue(runs.isEmpty())
        }

    /** Sends a message the device holds, then taps its Undo while nothing can be stored. */
    private fun TestScope.undoWhileFull() {
        serverDelaySeconds = 0
        outgoing(store = DeviceStore(store, OutboxStore)).send(message)
        runCurrent()
        store.full = true
        assertNotNull(toasts.messages.single().action).onClick()
        runCurrent()
        assertEquals("Couldn't cancel", toasts.messages.last().text)
    }

    /** Like Android's preferences on a full device: a write is dropped, and a commit says so. */
    private class FullableStore : InMemoryStringMapStore() {
        var full = false

        override fun write(values: Map<String, String>) {
            if (!full) super.write(values)
        }

        override fun commit(values: Map<String, String>): Boolean {
            write(values)
            return !full
        }
    }
}
