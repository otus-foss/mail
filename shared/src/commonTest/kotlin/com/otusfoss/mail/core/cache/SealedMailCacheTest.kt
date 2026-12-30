package com.otusfoss.mail.core.cache

import com.otusfoss.core.storage.KeyLife
import com.otusfoss.core.storage.MarkingTextCipher
import com.otusfoss.core.storage.TextCipher
import com.otusfoss.core.storage.isSealedText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SealedMailCacheTest : MailCacheContractTest() {
    private val kept = InMemoryMailCache()
    private val cipher = MarkingTextCipher()

    override fun newCache(): MailCache = SealedMailCache(InMemoryMailCache(), cipher)

    @Test
    fun whatIsKeptIsSealed() =
        runTest {
            SealedMailCache(kept, cipher).write("ada") {
                put(CacheKind.Body, "e1", "the body")
                putValue("Email", "s1")
            }

            assertTrue(isSealedText(kept.readAll("ada", CacheKind.Body).getValue("e1")))
            assertTrue(isSealedText(checkNotNull(kept.value("ada", "Email"))))
        }

    @Test
    fun aRowKeptUnsealedOrCopiedFromAnotherRowReadsAsMissing() =
        runTest {
            val cache = SealedMailCache(kept, cipher)
            cache.write("ada") {
                put(CacheKind.Email, "e1", "first")
                putValue("Email", "s1")
            }
            val first = kept.readAll("ada", CacheKind.Email).getValue("e1")
            val state = checkNotNull(kept.value("ada", "Email"))
            kept.write("ada") {
                put(CacheKind.Email, "e2", first)
                put(CacheKind.Email, "e3", "plain")
                putValue("Thread", state)
            }
            kept.write("bob") { put(CacheKind.Email, "e1", first) }

            assertEquals(mapOf("e1" to "first"), cache.readAll("ada", CacheKind.Email))
            assertEquals(emptyMap(), cache.read("ada", CacheKind.Email, listOf("e2", "e3")))
            assertEquals(emptyMap(), cache.readAll("bob", CacheKind.Email))
            assertNull(cache.value("ada", "Thread"))
        }

    @Test
    fun trimLeavesARowThatMayOpenAgainOnlyWhileTheKeyIsForThisProcess() =
        runTest {
            kept.write("ada") { put(CacheKind.Body, "1", "sealed by another key", receivedMillis = 1_000) }
            val spared = mapOf<String, SparedObject>("ada" to { _, _ -> false })

            SealedMailCache(kept, MarkingTextCipher(KeyLife.ProcessOnly))
                .trim(CacheKind.Body, TrimCutoffs(2_000), spared)
            assertEquals(setOf("1"), kept.readAll("ada", CacheKind.Body).keys)

            SealedMailCache(kept, cipher).trim(CacheKind.Body, TrimCutoffs(2_000), spared)
            assertEquals(emptySet(), kept.readAll("ada", CacheKind.Body).keys)
        }

    @Test
    fun aRowThatDoesNotOpenIsNotHeldUntilItIsSavedAgain() =
        runTest {
            val cache = SealedMailCache(kept, cipher)
            kept.write("ada") { put(CacheKind.Body, "e1", "sealed by a lost key") }

            repeat(2) { assertEquals(emptySet(), cache.held("ada", CacheKind.Body, listOf("e1"))) }

            cache.write("ada") { put(CacheKind.Body, "e1", "fetched again") }
            assertEquals(setOf("e1"), cache.held("ada", CacheKind.Body, listOf("e1")))
        }

    @Test
    fun aHeldRowIsOpenedOnceHoweverOftenItIsAskedAbout() =
        runTest {
            val opened = mutableListOf<String>()
            val counting =
                object : TextCipher by cipher {
                    override fun open(
                        sealed: String,
                        context: String,
                    ): String? = cipher.open(sealed, context).also { opened += checkNotNull(it) }
                }
            val cache = SealedMailCache(kept, counting, StandardTestDispatcher(testScheduler))
            val ids = (1..20).map { "e$it" }
            cache.write("ada") { ids.forEach { put(CacheKind.Body, it, "body $it") } }

            repeat(3) { assertEquals(ids.toSet(), cache.held("ada", CacheKind.Body, ids)) }
            assertEquals(20, opened.size)

            cache.write("ada") {
                put(CacheKind.Body, "new", "body new")
                remove(CacheKind.Body, listOf("e1"))
            }
            assertEquals(ids.drop(1).toSet() + "new", cache.held("ada", CacheKind.Body, ids + "new"))
            assertEquals("body new", opened.last())
            assertEquals(21, opened.size)

            cache.forget("ada")
            assertEquals(emptySet(), cache.held("ada", CacheKind.Body, ids))
        }

    @Test
    fun rowsAndValuesOpenOnTheGivenContextNotTheCallers() =
        runTest {
            val opening = MarkingDispatcher(StandardTestDispatcher(testScheduler))
            val openedThere = mutableListOf<Boolean>()
            val watching =
                object : TextCipher by cipher {
                    override fun open(
                        sealed: String,
                        context: String,
                    ): String? = cipher.open(sealed, context).also { openedThere += opening.running }
                }
            val cache = SealedMailCache(kept, watching, opening)
            cache.write("ada") {
                put(CacheKind.Email, "e1", "row")
                putValue("Email", "s1")
            }

            assertEquals(mapOf("e1" to "row"), cache.read("ada", CacheKind.Email, listOf("e1")))
            assertEquals("s1", cache.value("ada", "Email"))
            assertEquals(listOf(true, true), openedThere)
        }
}

/** Runs on [inner] and says whether a block it dispatched is [running] now. */
private class MarkingDispatcher(
    private val inner: CoroutineDispatcher,
) : CoroutineDispatcher() {
    var running = false
        private set

    override fun dispatch(
        context: CoroutineContext,
        block: Runnable,
    ) = inner.dispatch(context) {
        running = true
        try {
            block.run()
        } finally {
            running = false
        }
    }
}
