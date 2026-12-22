package com.otusfoss.mail.app

import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.MailScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** What takes a ticket off the top of the Inbox beyond filing its one mail, and what brings it back. */
@OptIn(ExperimentalCoroutinesApi::class)
class TicketLeavingTest {
    // A JVM test has no main thread, which the app's long-running work asks for.
    @BeforeTest
    fun setMain() = Dispatchers.setMain(Dispatchers.Unconfined)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private suspend fun TicketScene.shows(vararg ids: String) = await { ids() == ids.toList() }

    @Test
    fun undoingALaterMoveBringsNoTicketBack() =
        runTest {
            val scene = TicketScene(backgroundScope)
            scene.open("old", "m1")
            assertNotNull(scene.offer(MailAction.Archive, "m1")).run()
            scene.await { scene.mailboxes("m1") == """{"z":true}""" }
            val archive = scene.search(MailScope.Folder("ada", "z"))
            archive.refresh()
            scene.await { "m1" in scene.ids(archive) }
            val actions = scene.states.list.messageActions(archive)
            val row = scene.row("m1", archive)
            actions.moves.onMove(row, actions.moves.targets(row).first { it.folderId == "w" })
            scene.await { scene.mailboxes("m1") == """{"w":true}""" }

            scene.undo()

            scene.await { scene.mailboxes("m1") == """{"z":true}""" && "m1" in scene.ids(archive) }
            assertNotNull(scene.putAway("m1"), "Undo took back the move to Work only")
        }
}
