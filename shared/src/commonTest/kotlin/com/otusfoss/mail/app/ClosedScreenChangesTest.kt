package com.otusfoss.mail.app

import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.seen
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

/**
 * A change whose screen closes while it waits still goes out, but never one the user took back or
 * one of an account that was removed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ClosedScreenChangesTest {
    private val device = TicketDevice()
    private val answer = CompletableDeferred<Unit>()

    // A JVM test has no main thread, which the app's long-running work asks for.
    @BeforeTest
    fun setMain() = Dispatchers.setMain(Dispatchers.Unconfined)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    /** The Inbox of a screen that closes, right after [action] on `m1` waits behind a mark of `m2`. */
    private suspend fun CoroutineScope.closedAfter(action: MailAction): TicketScene {
        val screen = this + Job(coroutineContext[Job])
        val scene = TicketScene(screen, device)
        scene.open("old", "m1")
        device.held = { if ("Email/set" in it) answer.await() }
        assertNotNull(scene.offer(MailAction.Flag, "m2")).run()
        assertNotNull(scene.offer(action, "m1")).run()
        scene.await { "\"m1\"" in device.changes.saved.toString() }
        screen.cancel()
        return scene
    }

    @Test
    fun anArchiveStillGoesOutWithTheNextSend() =
        runTest {
            val scene = backgroundScope.closedAfter(MailAction.Archive)
            answer.complete(Unit)

            assertFalse(scene.services.resumeOutbox())
            assertEquals("""{"z":true}""", scene.mailboxes("m1"))
        }

    @Test
    fun anUndoneArchiveEndsInTheInbox() =
        runTest {
            val scene = backgroundScope.closedAfter(MailAction.Archive)
            scene.undo()
            answer.complete(Unit)

            scene.await { device.changes.saved.isEmpty() }
            scene.services.resumeOutbox()
            assertEquals("""{"a":true}""", scene.mailboxes("m1"))
        }

    @Test
    fun anUndoneMarkEndsUnread() =
        runTest {
            val scene = backgroundScope.closedAfter(MailAction.Read)
            scene.undo()
            answer.complete(Unit)

            scene.await { device.changes.saved.isEmpty() }
            scene.services.resumeOutbox()
            assertFalse(device.server.seen("m1"))
        }

    @Test
    fun anAccountRemovedAfterAnUndoLeavesTheMailInTheInbox() =
        runTest {
            val scene = backgroundScope.closedAfter(MailAction.Archive)
            scene.undo()
            answer.complete(Unit)

            scene.services.accounts.remove(ADA_LOGIN.id)

            assertEquals("""{"a":true}""", scene.mailboxes("m1"))
            assertEquals(emptyMap(), device.changes.saved)
        }

    @Test
    fun aRemovedAccountSendsNothingOnceItIsAddedAgain() =
        runTest {
            val scene = backgroundScope.closedAfter(MailAction.Archive)
            device.server.down = true
            answer.complete(Unit)
            scene.services.accounts.remove(ADA_LOGIN.id)
            val sent = device.server.calls("Email/set").size

            device.server.down = false
            val again = TicketScene(backgroundScope, device)
            again.open("old", "m1")
            assertFalse(again.services.resumeOutbox())

            assertEquals(sent, device.server.calls("Email/set").size)
            assertEquals("""{"a":true}""", again.mailboxes("m1"))
        }
}
