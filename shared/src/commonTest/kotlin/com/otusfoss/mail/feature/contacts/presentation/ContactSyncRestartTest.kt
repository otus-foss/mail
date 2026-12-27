package com.otusfoss.mail.feature.contacts.presentation

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.contacts.domain.ContactCard
import com.otusfoss.mail.feature.contacts.domain.ContactEdit
import com.otusfoss.mail.feature.contacts.domain.ContactStore
import com.otusfoss.mail.feature.contacts.domain.ContactWriteFailure
import com.otusfoss.mail.feature.contacts.domain.ContactsSnapshot
import com.otusfoss.mail.feature.contacts.presentation.FakeCardServer.Companion.BOOK
import com.otusfoss.mail.feature.contacts.presentation.FakeCardServer.Companion.card
import com.otusfoss.mail.feature.contacts.presentation.FakeCardServer.Companion.creates
import com.otusfoss.mail.feature.contacts.presentation.FakeCardServer.Companion.failure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** An app that stops, or a server that fails, in the middle of an import neither loses nor doubles a card. */
@OptIn(ExperimentalCoroutinesApi::class)
class ContactSyncRestartTest {
    @Test
    fun anImportStoppedBeforeOrAfterTheServerStoredItGoesOnAfterARestart() =
        runTest {
            listOf(false, true).forEach { stored ->
                val server = FakeCardServer(limit = 2)
                val stopAt = "create Alan, Joan"
                val stop: suspend (String) -> Unit = { if (it == stopAt) awaitCancellation() }
                if (stored) server.beforeAnswer = stop else server.beforeRequest = stop
                val store = DeviceStore(InMemoryStringMapStore(), ContactStore)
                val app = CoroutineScope(coroutineContext + Job())
                ContactSync(server, store, app).add(creates("Ada", "Grace", "Alan", "Joan", "Radia")) {}
                runCurrent()
                app.cancel()
                runCurrent()
                server.beforeAnswer = {}
                server.beforeRequest = {}

                val sync = ContactSync(server, store, this)
                sync.flush {}
                assertEquals(listOf("Ada", "Alan", "Grace", "Joan", "Radia"), server.names)
                assertTrue(sync.edits.isEmpty())
            }
        }

    /** The page may load a card before the lookup finds it, and two rows with one key crash the list. */
    @Test
    fun aCardThePageLoadedAlreadyIsListedOnceWhenTheLookupFindsIt() =
        runTest {
            val server = FakeCardServer(limit = 2)
            server.beforeAnswer = { if (it.startsWith("create")) throw failure(ContactWriteFailure.Offline) }
            val sync = ContactSync(server, null, this)
            sync.add(creates("Ada", "Grace")) {}
            runCurrent()
            server.beforeAnswer = {}

            val loaded = server.cards.map { (key, card) -> ContactCard(key, card, listOf(BOOK)) }
            var page = ContactsSnapshot(emptyList(), loaded, hasContacts = true)
            sync.flush { page = it(page) }
            assertEquals(server.cards.keys.toList(), page.cards.map { it.key })
            assertTrue(sync.edits.isEmpty())
        }

    @Test
    fun anyMixOfFailuresAndRestartsEndsWithEachCardOnce() =
        runTest { repeat(300) { ImportRun(this, seed = it).check() } }

    /** An import of 1 to 40 cards, some changed on the way, over a connection that fails at random. */
    private class ImportRun(
        private val scope: TestScope,
        private val seed: Int,
    ) {
        private val random = Random(seed)
        private val server =
            FakeCardServer(limit = random.nextInt(1, 12)).apply {
                looksUpTogether =
                    random.nextBoolean()
            }
        private val store = DeviceStore(InMemoryStringMapStore(), ContactStore)
        private val old = List(random.nextInt(8)) { server.put("Old $it") }
        private val creates = creates(*Array(random.nextInt(1, 40)) { "Card $it" })
        private val expected = creates.associate { it.key to it.card.title }.toMutableMap()

        suspend fun check() {
            server.beforeRequest = { failAtRandom() }
            server.beforeAnswer = { failAtRandom() }
            var app = CoroutineScope(scope.coroutineContext + Job())
            var sync = ContactSync(server, store, app)
            sync.add((creates + old.map { ContactEdit.Delete("delete ${it.cardId}", it) }).shuffled(random)) {}
            repeat(8) { round ->
                scope.runCurrent()
                if (random.nextInt(3) == 0) {
                    app.cancel()
                    scope.runCurrent()
                    app = CoroutineScope(scope.coroutineContext + Job())
                    sync = ContactSync(server, store, app)
                } else {
                    change(sync, round)
                }
                sync.flush {}
            }
            server.beforeRequest = {}
            server.beforeAnswer = {}
            // A restart sends the changes again that were set aside after failing too often.
            sync = ContactSync(server, store, app)
            sync.flush {}
            app.cancel()
            assertTrue(sync.edits.isEmpty(), "Seed $seed leaves ${sync.edits}")
            assertEquals(expected.values.sorted(), server.names, "Seed $seed")
        }

        /** Changes a card the queue still knows by its first key. */
        private fun change(
            sync: ContactSync,
            round: Int,
        ) {
            val waiting = sync.edits.filterIsInstance<ContactEdit.Create>().ifEmpty { return }
            val edit = waiting.random(random)
            if (sync.edits.any { it.key == edit.key && it != edit }) return
            if (random.nextBoolean()) {
                expected[edit.key] = "${edit.card.title} $round"
                val changed = card(expected.getValue(edit.key)).copy(uid = edit.card.uid)
                sync.add(listOf(ContactEdit.Update("change $round", edit.key, edit.card, changed))) {}
            }
        }

        private fun failAtRandom() {
            when (random.nextInt(10)) {
                0 -> throw failure(ContactWriteFailure.Offline)
                1 -> throw failure(ContactWriteFailure.Failing)
                2 -> error("unreadable reply")
            }
        }
    }
}
