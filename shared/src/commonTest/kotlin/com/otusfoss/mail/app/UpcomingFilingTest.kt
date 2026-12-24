package com.otusfoss.mail.app

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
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
import kotlin.test.assertNull

/** What the actions on an Upcoming row do to it, as the app wires them. */
@OptIn(ExperimentalCoroutinesApi::class)
class UpcomingFilingTest {
    // A JVM test has no main thread, which the app's long-running work asks for.
    @BeforeTest
    fun setMain() = Dispatchers.setMain(Dispatchers.Unconfined)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private val all = listOf("old", "m1", "paid")

    private suspend fun TicketScene.upcoming(pageScope: CoroutineScope): InboxFeedState {
        open()
        val page = states.list.feedOf(MailScope.Upcoming, pageScope)
        page.refresh()
        await { !page.loading && ids(page) == all }
        return page
    }

    private fun TicketScene.role(
        id: String,
        page: InboxFeedState,
    ) = row(id, page).location.mailboxRole

    @Test
    fun anArchivedRowStaysAndUndoPutsItBack() =
        runTest {
            val scene = TicketScene(backgroundScope)
            val page = scene.upcoming(backgroundScope)

            assertNotNull(scene.offer(MailAction.Archive, "m1", list = page)).run()

            assertEquals(all, scene.ids(page))
            assertEquals(MailboxRole.Archive, scene.role("m1", page))
            assertNull(scene.offer(MailAction.Archive, "m1", list = page), "Not offered again")
            scene.await { scene.mailboxes("m1") == """{"z":true}""" && !page.loading }
            assertEquals(all, scene.ids(page))
            assertEquals(MailboxRole.Archive, scene.role("m1", page))
            assertEquals(listOf("Email archived"), scene.toasts())

            scene.undo()

            scene.await { scene.role("m1", page) == MailboxRole.Inbox && !page.loading }
            assertEquals(all, scene.ids(page))
            assertEquals("""{"a":true}""", scene.mailboxes("m1"))
        }

    @Test
    fun aRefusedMoveLeavesTheRowWhereItWas() =
        runTest {
            val scene = TicketScene(backgroundScope)
            val page = scene.upcoming(backgroundScope)
            scene.server.refusedUpdates = setOf("m1")

            assertNotNull(scene.offer(MailAction.Archive, "m1", list = page)).run()

            scene.await { page.notice != null && scene.role("m1", page) == MailboxRole.Inbox }
            assertEquals(all, scene.ids(page))
            assertEquals(setOf("a"), scene.row("m1", page).location.mailboxIds)
        }

    @Test
    fun aMoveToAFolderKeepsTheRowThereAndTheInboxLosesIt() =
        runTest {
            val scene = TicketScene(backgroundScope)
            val page = scene.upcoming(backgroundScope)
            val row = scene.row("m1", page)
            val actions = scene.states.list.messageActions(page)

            actions.moves.onMove(row, actions.moves.targets(row).first { it.folderId == "w" })

            assertEquals(all, scene.ids(page))
            assertEquals("Work", scene.row("m1", page).location.mailbox)
            scene.await { scene.mailboxes("m1") == """{"w":true}""" && !page.loading }
            assertEquals("Work", scene.row("m1", page).location.mailbox)

            scene.undo()

            scene.await { scene.role("m1", page) == MailboxRole.Inbox && !page.loading }
            assertEquals(all, scene.ids(page))
            assertEquals("""{"a":true}""", scene.mailboxes("m1"))
        }

    @Test
    fun aRowPutInReadLaterStaysAndTheSameControlTakesItOffAgain() =
        runTest {
            val scene = TicketScene(backgroundScope, behavior = readLaterOn())
            val page = scene.upcoming(backgroundScope)

            assertNotNull(scene.offer(MailAction.ReadLater, "m1", list = page)).run()

            assertEquals(all, scene.ids(page))
            assertEquals(setOf("a", "l"), scene.row("m1", page).location.mailboxIds)
            scene.await { scene.mailboxes("m1") == """{"a":true,"l":true}""" && !page.loading }
            assertEquals(all, scene.ids(page))
            assertEquals(emptyList(), scene.toasts(), "The control itself undoes it")

            assertNotNull(scene.offer(MailAction.ReadLater, "m1", list = page)).run()

            assertEquals(all, scene.ids(page))
            scene.await { scene.mailboxes("m1") == """{"a":true}""" && !page.loading }
            assertEquals(all, scene.ids(page))
            assertEquals(setOf("a"), scene.row("m1", page).location.mailboxIds)
        }

    @Test
    fun aRefusedReadLaterLeavesTheRowAsItWas() =
        runTest {
            val scene = TicketScene(backgroundScope, behavior = readLaterOn())
            val page = scene.upcoming(backgroundScope)
            scene.server.refusedUpdates = setOf("m1")

            assertNotNull(scene.offer(MailAction.ReadLater, "m1", list = page)).run()

            scene.await { page.notice != null && scene.row("m1", page).location.mailboxIds == setOf("a") }
            assertEquals(all, scene.ids(page))
        }

    @Test
    fun aRefusedArchiveKeepsAReadLaterChosenMeanwhile() =
        runTest {
            val device = TicketDevice()
            val scene = TicketScene(backgroundScope, device, behavior = readLaterOn())
            val page = scene.upcoming(backgroundScope)
            val answer = CompletableDeferred<Unit>()
            var changes = 0
            // The server refuses the Archive, the first change, and saves the other.
            device.held = { body ->
                if ("Email/set" in body) {
                    val archive = changes++ == 0
                    if (archive) answer.await()
                    scene.server.refusedUpdates = if (archive) setOf("m1") else emptySet()
                }
            }

            assertNotNull(scene.offer(MailAction.Archive, "m1", list = page)).run()
            assertNotNull(scene.offer(MailAction.ReadLater, "m1", list = page)).run()
            answer.complete(Unit)

            scene.await { page.notice != null && scene.mailboxes("m1") == """{"a":true,"l":true}""" }
            assertEquals(setOf("a", "l"), scene.row("m1", page).location.mailboxIds)
            assertEquals(MailboxRole.Inbox, scene.role("m1", page))
        }

    private fun readLaterOn() = MailBehaviorState(initial = MailBehavior(readLater = true))

    @Test
    fun takingOffTheFolderItShowsFromKeepsTheRowAndShowsItFromAnother() =
        runTest {
            val scene = TicketScene(backgroundScope)
            val page = scene.upcoming(backgroundScope)

            suspend fun toggle(folderId: String) {
                val row = scene.row("paid", page)
                val actions = scene.states.list.messageActions(page)
                val target = actions.moves.listed(row).first { it.folderId == folderId }
                assertNotNull(actions.moves.label(row, target)).apply()
                scene.await { !page.loading }
            }
            toggle("w")
            scene.await { scene.mailboxes("paid") == """{"r":true,"w":true}""" }

            toggle("r")

            scene.await { scene.mailboxes("paid") == """{"w":true}""" && !page.loading }
            scene.await { scene.row("paid", page).location.mailbox == "Work" }
            assertEquals(all, scene.ids(page))
        }

    @Test
    fun aRowSentToTrashGoesAndUndoBringsItBack() = goesAndComesBack(MailAction.Trash, mailbox = "t")

    @Test
    fun aRowMarkedAsSpamGoesAndUndoBringsItBack() = goesAndComesBack(MailAction.Spam, mailbox = "j")

    @Test
    fun aRefusedTrashBringsTheRowBack() = refusedRowComesBack(MailAction.Trash)

    @Test
    fun aRefusedSpamMarkBringsTheRowBack() = refusedRowComesBack(MailAction.Spam)

    private fun goesAndComesBack(
        action: MailAction,
        mailbox: String,
    ) = runTest {
        val scene = TicketScene(backgroundScope)
        val page = scene.upcoming(backgroundScope)

        assertNotNull(scene.offer(action, "m1", list = page)).run()

        assertEquals(listOf("old", "paid"), scene.ids(page))
        scene.await { scene.mailboxes("m1") == """{"$mailbox":true}""" }

        scene.undo()

        scene.await { scene.ids(page) == all }
    }

    private fun refusedRowComesBack(action: MailAction) =
        runTest {
            val scene = TicketScene(backgroundScope)
            val page = scene.upcoming(backgroundScope)
            scene.server.refusedUpdates = setOf("m1")

            assertNotNull(scene.offer(action, "m1", list = page)).run()

            scene.await { page.notice != null && scene.ids(page).toSet() == all.toSet() }
        }
}
