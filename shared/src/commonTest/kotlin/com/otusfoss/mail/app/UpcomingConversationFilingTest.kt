package com.otusfoss.mail.app

import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * The actions on the Upcoming row of an archived booking with an answer in the inbox do to the
 * server what the same actions on the Inbox's own row of that conversation do.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UpcomingConversationFilingTest {
    // A JVM test has no main thread, which the app's long-running work asks for.
    @BeforeTest
    fun setMain() = Dispatchers.setMain(Dispatchers.Unconfined)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    /** The app where the archived ticket `old` has a newer answer, `again`, in the inbox. */
    private suspend fun answered(scope: CoroutineScope): TicketScene {
        val scene = TicketScene(scope)
        scene.reply("again", to = "old")
        scene.open()
        return scene
    }

    private suspend fun TicketScene.upcomingPage(
        pageScope: CoroutineScope,
        shows: String = "again",
    ): InboxFeedState {
        val page = states.list.feedOf(MailScope.Upcoming, pageScope)
        page.refresh()
        await { !page.loading && shows in ids(page) }
        return page
    }

    private fun TicketScene.filed() = listOf(mailboxes("old"), mailboxes("again"))

    @Test
    fun theRowOffersWhatTheInboxRowDoes() =
        runTest {
            val scene = answered(backgroundScope)
            val page = scene.upcomingPage(backgroundScope)

            assertEquals(scene.row("again").id, scene.row("again", page).id)
            assertNotNull(scene.offer(MailAction.Archive, "again", list = page))
            assertNull(page.messages.firstOrNull { it.emailId == "old" })
        }

    @Test
    fun readingItOnUpcomingShowsInTheInbox() =
        runTest {
            val scene = answered(backgroundScope)
            val page = scene.upcomingPage(backgroundScope)

            assertNotNull(scene.offer(MailAction.Read, "again", list = page)).run()

            scene.await { !scene.row("again").attributes.unread && !scene.row("again", page).attributes.unread }
        }

    @Test
    fun movingItMovesWhatMovingTheInboxRowMoves() =
        runTest { assertSameFiling { scene, list -> scene.moveToWork(list) } }

    @Test
    fun deletingItDeletesWhatDeletingTheInboxRowDeletes() =
        runTest {
            assertSameFiling { scene, list -> assertNotNull(scene.offer(MailAction.Trash, "again", list = list)).run() }
        }

    /** The row's thread is in the inbox and, with an earlier answer, in Work. */
    private suspend fun inboxAndWork(scope: CoroutineScope): TicketScene {
        val scene = TicketScene(scope)
        scene.reply("labelled", to = "m1", box = "w")
        scene.open()
        return scene
    }

    private suspend fun TicketScene.archiveFromInboxAndWork(page: InboxFeedState) {
        await { row("m1", page).location.mailboxIds == setOf("a", "w") }
        assertNotNull(offer(MailAction.Archive, "m1", list = page)).run()
    }

    @Test
    fun aRefusedArchiveKeepsEveryFolderOfTheThread() =
        runTest {
            val scene = inboxAndWork(backgroundScope)
            val page = scene.upcomingPage(backgroundScope, shows = "m1")
            scene.server.refusedUpdates = setOf("m1")

            scene.archiveFromInboxAndWork(page)

            scene.await { page.notice != null }
            assertEquals(setOf("a", "w"), scene.row("m1", page).location.mailboxIds)
        }

    @Test
    fun aSavedArchiveKeepsTheThreadsOtherFolder() =
        runTest {
            val scene = inboxAndWork(backgroundScope)
            val page = scene.upcomingPage(backgroundScope, shows = "m1")

            scene.archiveFromInboxAndWork(page)

            assertEquals(setOf("z", "w"), scene.row("m1", page).location.mailboxIds)
        }

    private fun TicketScene.moveToWork(list: InboxFeedState) {
        val row = row("again", list)
        val actions = states.list.messageActions(list)
        actions.moves.onMove(row, actions.moves.targets(row).first { it.folderId == "w" })
    }

    private suspend fun TestScope.assertSameFiling(act: (TicketScene, InboxFeedState) -> Unit) {
        val inbox = answered(backgroundScope)
        val before = inbox.filed()
        act(inbox, inbox.feed)
        inbox.await { inbox.filed() != before }

        val scene = answered(backgroundScope)
        act(scene, scene.upcomingPage(backgroundScope))

        scene.await { scene.filed() == inbox.filed() }
    }
}
