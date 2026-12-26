package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.mail.keywordPatch
import com.otusfoss.mail.core.messages.data.QueueScene.Companion.ROUND_TRIP
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.seen
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Many changes of one login made at once share requests and rewrites, and each caller hears its own answer. */
class BulkChangesTest {
    @Test
    fun aHundredArchivesTakeFewRequestsAndRewrites() =
        runTest {
            val scene = QueueScene(this, mails = 100)
            val ids = (1..100).map { "m$it" }
            val answers = with(scene) { ids.map { archive(it) }.awaitAll() }

            assertEquals(ids.map { setOf(it) }, answers)
            assertTrue(ids.all { scene.folders(it) == setOf("z") })
            assertTrue(
                scene.server.calls("Email/set").size <= 2,
                "Sent ${scene.server.calls("Email/set").size} requests",
            )
            assertTrue(scene.saved.writes <= 4, "Rewrote the queue ${scene.saved.writes} times")
            assertTrue(scene.saved.saved.isEmpty())
        }

    @Test
    fun oneArchiveStillTakesOneRequestAndTwoRewrites() =
        runTest {
            val scene = QueueScene(this)
            with(scene) { archive("m1").await() }

            assertEquals(1, scene.server.calls("Email/set").size)
            assertEquals(2, scene.saved.writes)
        }

    @Test
    fun aServerThatTakesFewObjectsGetsSmallBatches() =
        runTest {
            val limited = STALWART_SESSION.replace("jmap:core\": {}", "jmap:core\": {\"maxObjectsInSet\": 4}")
            val scene = QueueScene(this, mails = 10, session = limited)
            with(scene) { (1..10).map { archive("m$it") }.awaitAll() }

            val sizes = scene.server.calls("Email/set").map { (it.getValue("update") as JsonObject).size }
            assertTrue(sizes.all { it <= 4 }, "Batches of $sizes")
            assertTrue((1..10).all { scene.folders("m$it") == setOf("z") })
        }

    @Test
    fun anUndoWhileTheArchiveIsBeingSentWins() =
        runTest {
            val scene = QueueScene(this)
            with(scene) {
                val archive = archive("m1")
                delay(ROUND_TRIP / 2)
                val undo = undo("m1")
                assertEquals(listOf(setOf("m1"), setOf("m1")), awaitAll(archive, undo))
            }
            assertEquals(setOf("a"), scene.folders("m1"))
            assertTrue(scene.saved.saved.isEmpty())
        }

    @Test
    fun archiveThenUndoThenArchiveEndsArchived() =
        runTest {
            val scene = QueueScene(this)
            with(scene) { awaitAll(archive("m1"), undo("m1"), archive("m1")) }

            assertEquals(setOf("z"), scene.folders("m1"))
        }

    @Test
    fun eachCallerHearsOnlyAboutItsOwnEmails() =
        runTest {
            val scene = QueueScene(this)
            scene.server.refusedUpdates = setOf("m2")
            val answers = with(scene) { awaitAll(archive("m1"), archive("m2", "m3"), archive("m2")) }

            assertEquals(listOf(setOf("m1"), setOf("m3"), emptySet()), answers)
        }

    @Test
    fun aRefusedArchiveDoesNotTakeALaterChangeOfTheSameEmailWithIt() =
        runTest {
            val scene = QueueScene(this)
            scene.server.refusedUpdates = setOf("m2")
            with(scene) {
                val busy = archive("m1")
                delay(ROUND_TRIP / 2)
                val changes = listOf(busy, archive("m2", "m3"), change(arrayOf("m2"), keywordPatch("\$seen", true)))
                // The archives are answered; the mark, which waited for them, is on its way.
                delay(ROUND_TRIP * 2)
                server.refusedUpdates = emptySet()
                assertEquals(listOf(setOf("m1"), setOf("m3"), setOf("m2")), changes.awaitAll())
            }
            assertEquals(setOf("a"), scene.folders("m2"))
            assertTrue(scene.server.seen("m2"))
            assertEquals(3, scene.server.calls("Email/set").size)
        }

    @Test
    fun aSyncSendsWhatArrivedBeforeItAndShowsWhatArrivedDuringIt() =
        runTest {
            val scene = QueueScene(this)
            var atSync: Set<String>? = null
            with(scene) {
                val before = archive("m1")
                val sync =
                    async {
                        queue.syncing(ADA_LOGIN.id) {
                            atSync = folders("m1")
                            delay(ROUND_TRIP)
                        }
                    }
                delay(ROUND_TRIP * 3 / 2)
                val during = archive("m2")
                sync.await()
                assertEquals(setOf("m1"), before.await())
                assertEquals(setOf("m2"), during.await())
            }
            assertEquals(setOf("z"), atSync)
            assertEquals(setOf("z"), scene.folders("m2"))
        }

    @Test
    fun deletingForGoodWaitsForEveryMoveMadeBeforeIt() =
        runTest {
            val scene = QueueScene(this)
            var atDelete: List<Set<String>>? = null
            with(scene) {
                val moves = (1..3).map { archive("m$it") }
                val delete = async { queue.afterSending(ADA_LOGIN.id) { atDelete = (1..3).map { folders("m$it") } } }
                moves.awaitAll()
                delete.await()
            }
            assertEquals(List(3) { setOf("z") }, atDelete)
        }

    @Test
    fun offlineNothingIsDeletedForGoodWhileMovesWait() =
        runTest {
            val scene = QueueScene(this)
            scene.server.down = true
            with(scene) {
                val moves = (1..3).map { archive("m$it") }
                assertEquals((1..3).map { setOf("m$it") }, moves.awaitAll(), "They count as made")
                assertNull(queue.afterSending(ADA_LOGIN.id) { "ran" })
                server.down = false
                assertEquals("ran", queue.afterSending(ADA_LOGIN.id) { "ran" })
            }
            assertTrue((1..3).all { scene.folders("m$it") == setOf("z") })
        }
}
