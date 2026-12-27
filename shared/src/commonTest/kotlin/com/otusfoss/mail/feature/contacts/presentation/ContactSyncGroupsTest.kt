package com.otusfoss.mail.feature.contacts.presentation

import com.otusfoss.core.jscontact.Card
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.ContactCard
import com.otusfoss.mail.feature.contacts.domain.ContactEdit
import com.otusfoss.mail.feature.contacts.domain.ContactStore
import com.otusfoss.mail.feature.contacts.domain.ContactWriteFailure
import com.otusfoss.mail.feature.contacts.domain.ContactsSnapshot
import com.otusfoss.mail.feature.contacts.presentation.FakeCardServer.Companion.card
import com.otusfoss.mail.feature.contacts.presentation.FakeCardServer.Companion.creates
import com.otusfoss.mail.feature.contacts.presentation.FakeCardServer.Companion.failure
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** New cards and deletes that follow each other share a request, and each keeps an outcome of its own. */
@OptIn(ExperimentalCoroutinesApi::class)
class ContactSyncGroupsTest {
    private val server = FakeCardServer()

    @Test
    fun anImportAndADeleteOfManyTakeOneRequestPerBatch() =
        runTest {
            val sync = sync(server)
            send(sync, creates(*Array(2 * SAVE_BATCH) { "Card $it" }))
            assertEquals(2, server.requests.size)
            assertEquals(2 * SAVE_BATCH, server.cards.size)
            assertEquals(server.cards.keys, sync.renamed.values.toSet())

            send(sync, server.cards.keys.map { ContactEdit.Delete("delete ${it.cardId}", it) })
            assertEquals(4, server.requests.size)
            assertTrue(server.cards.isEmpty())
            assertTrue(sync.edits.isEmpty())
        }

    @Test
    fun aRequestTooSmallForTheGroupIsFollowedByAnother() =
        runTest {
            val server = FakeCardServer(limit = 2)
            send(sync(server), creates("Ada", "Grace", "Alan"))
            assertEquals(listOf("create Ada, Grace", "create Alan"), server.requests)
        }

    @Test
    fun aRefusedChangeLeavesTheOthersOfItsGroupAlone() =
        runTest {
            server.refuses = setOf("Grace")
            val old = listOf("Grace", "Joan").map { ContactEdit.Delete("delete $it", server.put(it)) }
            val sync = sync(server)
            send(sync, creates("Ada", "Grace", "Alan") + old)
            assertEquals(listOf("create Ada, Grace, Alan", "delete Grace, Joan"), server.requests)
            assertEquals(listOf("Ada", "Alan", "Grace"), server.names)
            assertEquals(listOf("Grace", "delete Grace").associateWith { ContactWriteFailure.Refused }, sync.refused)
            assertEquals(sync.refused.keys, sync.edits.ids())

            send(sync, listOf(ContactEdit.Delete("1", creates("Grace").single().key)))
            assertEquals(setOf("delete Grace"), sync.edits.ids(), "Deleting a refused card drops it")
        }

    @Test
    fun nothingCountsAsSentWhenEveryCardIsRefused() =
        runTest {
            server.refuses = setOf("Ada", "Grace")
            var told = 0
            sync(server).add(creates("Ada", "Grace"), flushed = { told++ }) { told++ }
            runCurrent()
            assertEquals(0, told)
        }

    @Test
    fun onlyNeighboursShareARequestSoTheOrderStays() =
        runTest {
            val (first, second, third) = listOf("One", "Two", "Three").map(server::put)
            val merged = creates("Merged").single()
            send(
                sync(server),
                listOf(ContactEdit.Delete("1", first)) + creates("Ada", "Grace") +
                    listOf(
                        ContactEdit.Update("2", second, card("Two"), card("Second")),
                        merged,
                        ContactEdit.Delete("3", second, waitsFor = merged.id),
                        ContactEdit.Delete("4", third, waitsFor = merged.id),
                    ),
            )
            // Deleting the updated card drops its update, as before.
            assertEquals(
                listOf("delete One", "create Ada, Grace, Merged", "delete Two, Three"),
                server.requests,
            )
        }

    @Test
    fun deletesThatWaitForARefusedCardAreNotInAGroup() =
        runTest {
            val (first, second) = listOf("One", "Two").map(server::put)
            server.refuses = setOf("Merged")
            val waiting = ContactEdit.Delete("1", first, waitsFor = "Merged")
            send(sync(server), creates("Merged") + waiting + ContactEdit.Delete("2", second))
            assertEquals(listOf("One"), server.names)
        }

    @Test
    fun aGroupWithoutAClearAnswerIsLookedUpOnceAndThenSentOneByOne() =
        runTest {
            // The server fails each request with Ada, but stored the others of the group.
            server.beforeRequest = { if (it == "create Ada") throw failure(ContactWriteFailure.Failing) }
            server.beforeAnswer = {
                if (it == "create Ada, Grace, Alan") {
                    server.cards.keys.removeAll { key -> server.cards[key]?.title == "Ada" }
                    error("unreadable reply")
                }
            }
            val sync = sync(server)
            send(sync, creates("Ada", "Grace", "Alan"))
            assertEquals(
                listOf("create Ada, Grace, Alan", "find Ada, Grace, Alan", "create Ada"),
                server.requests,
            )
            assertEquals(listOf("Alan", "Grace"), server.names)
            assertEquals(setOf("Ada"), sync.edits.ids())
            assertTrue(sync.refused.isEmpty(), "One failure of its own may be the server's")
            repeat(MAX_TRIES - 1) { sync.flush {} }
            assertEquals(mapOf("Ada" to ContactWriteFailure.Failing), sync.refused)
        }

    @Test
    fun aGroupTheServerRejectsAsAWholeIsSentOneByOne() =
        runTest {
            server.beforeRequest = { if (", " in it) throw failure(ContactWriteFailure.Refused) }
            val sync = sync(server)
            send(sync, creates("Ada", "Grace"))
            assertEquals(listOf("create Ada, Grace", "create Ada", "create Grace"), server.requests)
            assertTrue(sync.edits.isEmpty() && sync.refused.isEmpty())
        }

    @Test
    fun aServerThatFailsEveryRequestIsAskedOnlyAsOftenAsTheLimit() =
        runTest {
            server.beforeRequest = { throw failure(ContactWriteFailure.Failing) }
            val sync = sync(server)
            val names = Array(10) { "Card $it" }
            send(sync, creates(*names))
            assertEquals(MAX_UNCLEAR, server.requests.size)
            assertEquals(names.toSet(), sync.edits.ids())

            server.beforeRequest = {}
            sync.flush {}
            assertEquals(MAX_UNCLEAR + 2, server.requests.size, "Once it works, one lookup and one request")
            assertEquals(names.toList(), server.names)
        }

    @Test
    fun aLostAnswerIsLookedUpInOneRequestAndTheMissingCardsGoTogether() =
        runTest {
            server.beforeAnswer = {
                server.cards.keys.removeAll { key -> server.cards[key]?.title in setOf("Ada", "Grace") }
                throw failure(ContactWriteFailure.Offline)
            }
            val sync = sync(server)
            send(sync, creates("Ada", "Grace", "Alan"))
            server.beforeAnswer = {}
            var shown = ContactsSnapshot(emptyList(), emptyList(), hasContacts = true)
            sync.flush { shown = it(shown) }
            assertEquals(listOf("find Ada, Grace, Alan", "create Ada, Grace"), server.requests.drop(1))
            assertEquals(server.cards.keys, shown.cards.map { it.key }.toSet())
            assertTrue(sync.edits.isEmpty())
        }

    @Test
    fun aServerThatCannotLookUpSeveralCardsIsAskedForEach() =
        runTest {
            server.looksUpTogether = false
            server.beforeAnswer = { throw failure(ContactWriteFailure.Offline) }
            val sync = sync(server)
            send(sync, creates("Ada", "Grace"))
            server.beforeAnswer = {}
            sync.flush {}
            assertEquals(listOf("find Ada, Grace", "find Ada", "find Grace"), server.requests.drop(1))
            assertEquals(listOf("Ada", "Grace"), server.names)
            assertTrue(sync.edits.isEmpty())
        }

    @Test
    fun aChangeMadeWhileItsCardIsInAGroupIsSentAfterIt() =
        runTest {
            val release = CompletableDeferred<Unit>()
            server.beforeRequest = { release.await() }
            val sync = sync(server)
            val (ada, grace) = creates("Ada", "Grace")
            send(sync, listOf(ada, grace))
            send(sync, listOf(ContactEdit.Update("1", ada.key, ada.card, card("Ada Lovelace"))))
            send(sync, listOf(ContactEdit.Delete("2", grace.key)))
            release.complete(Unit)
            runCurrent()
            assertEquals(listOf("create Ada, Grace", "update Ada Lovelace", "delete Grace"), server.requests)
            assertEquals(listOf("Ada Lovelace"), server.names)
        }

    @Test
    fun aCardFoundAfterALostAnswerIsNotShownTwice() =
        runTest {
            server.beforeAnswer = { throw failure(ContactWriteFailure.Offline) }
            val sync = sync(server)
            send(sync, creates("Ada", "Grace"))
            server.beforeAnswer = {}
            val loaded = server.cards.map { (key, card) -> contact(key, card) }
            var shown = ContactsSnapshot(emptyList(), loaded, hasContacts = true)
            sync.flush { shown = it(shown) }
            assertEquals(server.cards.keys.toList(), shown.cards.map { it.key })
        }

    @Test
    fun deletingACardWhoseAnswerWasLostDeletesItOnTheServerToo() =
        runTest {
            server.beforeAnswer = { throw failure(ContactWriteFailure.Offline) }
            val sync = sync(server)
            val (ada, grace) = creates("Ada", "Grace")
            send(sync, listOf(ada, grace))
            server.beforeAnswer = {}
            send(sync, listOf(ContactEdit.Delete("1", grace.key)))
            assertEquals(listOf("Ada"), server.names)
            assertTrue(sync.edits.isEmpty())
        }

    @Test
    fun readingTheStoreAgainWhileSendingStoresNoCardTwice() =
        runTest {
            val server = FakeCardServer(limit = 2)
            val sync = ContactSync(server, DeviceStore(InMemoryStringMapStore(), ContactStore), this)
            server.beforeRequest = { if (it == "create Alan, Joan") sync.reload() }
            send(sync, creates("Ada", "Grace", "Alan", "Joan", "Radia"))
            assertEquals(listOf("Ada", "Alan", "Grace", "Joan", "Radia"), server.names)
            assertTrue(sync.edits.isEmpty())
        }

    @Test
    fun aBatchThatNeverGetsThroughGoesAgainInSmallerOnes() =
        runTest {
            server.beforeRequest = {
                if (it.startsWith("create") && it.count { c -> c == ',' } >= RETRY_BATCH) {
                    throw failure(ContactWriteFailure.Offline)
                }
            }
            val sync = sync(server)
            send(sync, creates(*Array(2 * RETRY_BATCH) { "Card $it" }))
            sync.flush {}
            assertEquals(2 * RETRY_BATCH, server.cards.size)
        }

    private fun contact(
        key: CardKey,
        card: Card,
    ) = ContactCard(key, card, listOf(FakeCardServer.BOOK))

    private fun TestScope.send(
        sync: ContactSync,
        edits: List<ContactEdit>,
    ) {
        sync.add(edits) {}
        runCurrent()
    }
}
