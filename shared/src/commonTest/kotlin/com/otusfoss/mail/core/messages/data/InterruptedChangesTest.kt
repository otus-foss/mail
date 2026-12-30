package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.messages.data.QueueScene.Companion.ROUND_TRIP
import com.otusfoss.mail.testing.ADA_LOGIN
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Changes survive a closed app, a closed screen, and an account removal that stops. */
class InterruptedChangesTest {
    @Test
    fun anAppClosedWhileTheFirstRequestRunsLosesNoChange() =
        runTest {
            val scene = QueueScene(this, mails = 100)
            val process =
                launch {
                    with(scene) {
                        archive("m1")
                        delay(ROUND_TRIP / 2)
                        (2..100).forEach { archive("m$it") }
                    }
                }
            delay(ROUND_TRIP * 3 / 4)
            process.cancelAndJoin()
            assertTrue(scene.server.calls("Email/set").isEmpty(), "The app closed before any answer")

            assertFalse(scene.restarted().flushAll())
            assertTrue((1..100).all { scene.folders("m$it") == setOf("z") })
        }

    @Test
    fun aFinishedSendKeepsTheChangesThatArrivedMeanwhile() =
        runTest {
            val scene = QueueScene(this)
            val process =
                launch {
                    with(scene) {
                        archive("m1", "m2")
                        delay(ROUND_TRIP / 2)
                        undo("m2")
                        archive("m3")
                    }
                }
            // Between the first answer, which writes back what is left, and the second one.
            delay(ROUND_TRIP * 3 / 2)
            process.cancelAndJoin()
            assertEquals(1, scene.server.calls("Email/set").size)

            assertFalse(scene.restarted().flushAll())
            assertEquals(listOf(setOf("z"), setOf("a"), setOf("z")), (1..3).map { scene.folders("m$it") })
        }

    @Test
    fun aConnectionThatDropsBeforeTheAnswerKeepsTheChangesInOrder() =
        runTest {
            val scene = QueueScene(this)
            with(scene) {
                answersLost = true
                val archives = listOf(archive("m1"), archive("m2"))
                delay(ROUND_TRIP / 2)
                val undo = undo("m2")
                assertEquals(listOf(setOf("m1"), setOf("m2"), setOf("m2")), (archives + undo).awaitAll())
                answersLost = false
                assertFalse(queue.flushAll())
            }
            assertEquals(listOf(setOf("z"), setOf("a")), listOf("m1", "m2").map { scene.folders(it) })
            assertTrue(scene.saved.saved.isEmpty())
        }

    @Test
    fun aCallerThatStopsWaitingLeavesTheOthersTheirChangesAndAnswers() =
        runTest {
            val scene = QueueScene(this)
            scene.server.refusedUpdates = setOf("m3")
            with(scene) {
                val sending = archive("m1")
                val others = listOf(archive("m2"), archive("m3"))
                delay(ROUND_TRIP / 2)
                sending.cancelAndJoin()
                assertEquals(listOf(setOf("m2"), emptySet()), others.awaitAll())
            }
            assertEquals(setOf("z"), scene.folders("m1"), "Its own change was saved, so it goes too")
            assertTrue(scene.saved.saved.isEmpty())
        }

    @Test
    fun aCallerThatStopsWaitingDuringItsSaveLeavesItsChangeInTheStore() =
        runTest {
            val scene = QueueScene(this)
            with(scene) {
                val closed = archive("m1")
                yield()
                closed.cancelAndJoin()
                assertFalse(queue.flushAll())
            }
            assertEquals(setOf("z"), scene.folders("m1"))
        }

    @Test
    fun aRefusalAfterADroppedConnectionReachesTheCallerThatStillWaits() =
        runTest {
            val scene = QueueScene(this)
            scene.server.refusedUpdates = setOf("m2")
            with(scene) { assertEquals(listOf(emptySet()), behindTwoSyncs { listOf(archive("m2")) }) }
        }

    @Test
    fun aRefusalOfTwoChangesOfOneMailReachesOnlyTheLater() =
        runTest {
            val scene = QueueScene(this)
            scene.server.refusedUpdates = setOf("m2")
            with(scene) {
                assertEquals(listOf(setOf("m2"), emptySet()), behindTwoSyncs { listOf(archive("m2"), undo("m2")) })
            }
        }

    /**
     * The answers to [changes] once two syncs that got the login first sent them: the connection
     * drops during the first sync's sends, and the second sync's send gets the server's answer.
     */
    private suspend fun QueueScene.behindTwoSyncs(changes: suspend CoroutineScope.() -> List<Deferred<Set<String>>>) =
        coroutineScope {
            answersLost = true
            val busy = archive("m1")
            delay(ROUND_TRIP / 4)
            val syncs = List(2) { async { queue.syncing(ADA_LOGIN.id) {} } }
            val waiting = changes()
            syncs.first().await()
            answersLost = false
            (syncs + busy).awaitAll()
            waiting.awaitAll().also { assertTrue(saved.saved.isEmpty()) }
        }

    @Test
    fun anUndoAfterTheScreenClosedTakesTheChangeBack() =
        runTest {
            val scene = QueueScene(this)
            with(scene) {
                val busy = archive("m1")
                val closed = archive("m2")
                delay(ROUND_TRIP / 2)
                val behind = archive("m3")
                delay(ROUND_TRIP / 4)
                closed.cancelAndJoin()
                behind.cancelAndJoin()
                awaitAll(busy, undo("m2"), undo("m3"))
            }
            assertEquals(listOf(setOf("z"), setOf("a"), setOf("a")), (1..3).map { scene.folders("m$it") })
            assertTrue(scene.saved.saved.isEmpty())
        }

    @Test
    fun changesOfAnotherAccountLeaveAClosedScreensChangeAndItsUndoAlone() =
        runTest {
            val scene = QueueScene(this)
            val grace = ADA_LOGIN.copy(id = "grace")
            scene.logins.save(grace, "secret")
            with(scene) {
                val closed = archive("m1")
                delay(ROUND_TRIP / 2)
                closed.cancelAndJoin()
                val other = async { queue.update(grace.id, mapOf("m2" to QueueScene.ARCHIVE)) }
                assertEquals(setOf("m2"), other.await())
                assertEquals(setOf("a"), folders("m1"), "Only its own account's next send takes it")
                undo("m1").await()
            }
            assertEquals(listOf(setOf("a"), setOf("z")), listOf("m1", "m2").map { scene.folders(it) })
            assertTrue(scene.saved.saved.isEmpty())
        }

    @Test
    fun aRemovalSendsWhatWasJustMadeWhileTheLoginCanSignIn() =
        runTest {
            val scene = QueueScene(this)
            coroutineScope {
                with(scene) {
                    archive("m1")
                    launch { queue.removing(ADA_LOGIN.id) }
                }
            }
            assertEquals(setOf("z"), scene.folders("m1"))
        }

    @Test
    fun aRemovedLoginTakesTheChangesThatStillWaitWithIt() =
        runTest {
            val scene = QueueScene(this)
            with(scene) {
                server.down = true
                archive("m1").await()
                val waiting = archive("m2")
                delay(ROUND_TRIP / 2)
                val late = archive("m3")
                val removal =
                    launch {
                        logins.remove(ADA_LOGIN.id)
                        queue.removed(ADA_LOGIN.id)
                    }
                joinAll(waiting, late, removal)
                server.down = false
            }
            assertTrue(scene.saved.saved.isEmpty())
            assertFalse(scene.restarted().flushAll())
            assertTrue(scene.server.calls("Email/set").isEmpty())
        }
}
