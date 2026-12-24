package com.otusfoss.mail.app

import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.threadMails
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * Delete and Spam on Upcoming take a row away for good. The booking in Receipts, `paid`, and the archived
 * ticket, `old`, each have a newer answer: only the answer is filed, and the mail that stays loses its date.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UpcomingDeleteTest {
    // A JVM test has no main thread, which the app's long-running work asks for.
    @BeforeTest
    fun setMain() = Dispatchers.setMain(Dispatchers.Unconfined)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private suspend fun answered(
        scope: CoroutineScope,
        device: TicketDevice = TicketDevice(),
    ): TicketScene {
        val scene = TicketScene(scope, device)
        scene.reply("booked", to = "paid", box = "z")
        scene.reply("again", to = "old")
        scene.open()
        return scene
    }

    private suspend fun TicketScene.upcomingPage(pageScope: CoroutineScope): InboxFeedState {
        val page = states.list.feedOf(MailScope.Upcoming, pageScope)
        page.refresh()
        await { !page.loading && conversations(page) == ALL }
        return page
    }

    /** The dated mail of each row's conversation, soonest first. */
    private fun TicketScene.conversations(list: InboxFeedState) =
        ids(list).map { id -> row(id, list).threadMails.map { it.emailId }.first { it in ALL } }

    private suspend fun TicketScene.load(page: InboxFeedState) {
        page.refresh()
        await { !page.loading }
    }

    private fun TicketScene.dated(id: String) = services.dates.kept[MessageKey("ada", id)].isNotEmpty()

    @Test
    fun aDeletedRowStaysAwayAtTheNextLoad() = filedAwayForGood(MailAction.Trash, box = "t")

    @Test
    fun aRowMarkedAsSpamStaysAway() = filedAwayForGood(MailAction.Spam, box = "j")

    private fun filedAwayForGood(
        action: MailAction,
        box: String,
    ) = runTest {
        val scene = answered(backgroundScope)
        val page = scene.upcomingPage(backgroundScope)

        assertNotNull(scene.offer(action, "booked", list = page)).run()
        scene.await { scene.mailboxes("booked") == """{"$box":true}""" }
        scene.load(page)

        assertEquals(listOf("old", "m1"), scene.conversations(page))
        assertEquals("""{"r":true}""", scene.mailboxes("paid"), "The mail that stays is not moved")
        assertEquals(1, scene.toasts().size, "The move's own toast")
    }

    @Test
    fun undoBringsTheRowBackWithItsDate() =
        runTest {
            val scene = answered(backgroundScope)
            val page = scene.upcomingPage(backgroundScope)
            assertNotNull(scene.offer(MailAction.Trash, "booked", list = page)).run()
            scene.await { scene.mailboxes("booked") == """{"t":true}""" }

            scene.undo()

            scene.await { scene.conversations(page) == ALL && !page.loading }
            assertEquals(true, scene.dated("paid"))
        }

    @Test
    fun aRefusedDeleteGivesTheDateBack() =
        runTest {
            val scene = answered(backgroundScope)
            val page = scene.upcomingPage(backgroundScope)
            scene.server.refusedUpdates = setOf("booked")

            assertNotNull(scene.offer(MailAction.Trash, "booked", list = page)).run()
            scene.await { page.notice != null }
            scene.load(page)

            assertEquals(ALL, scene.conversations(page))
            assertEquals(true, scene.dated("paid"))
        }

    /** The date the user chose comes back as well. */
    @Test
    fun aDeleteThatWaitedAndIsRefusedAfterARestartGivesTheDateBack() =
        runTest {
            val device = TicketDevice()
            val scene = answered(backgroundScope, device)
            val page = scene.upcomingPage(backgroundScope)
            scene.server.refused = setOf("Email/set")
            scene.server.refusalType = "serverUnavailable"
            val paid = MessageKey("ada", "paid")
            val date =
                scene.services.dates.kept[paid]
                    .single()
            val chosen = date.copy(day = date.day.plus(3, DateTimeUnit.DAY), found = date.day)
            scene.services.dates.kept
                .change(paid, date, chosen)

            assertNotNull(scene.offer(MailAction.Trash, "booked", list = page)).run()
            scene.await { device.changes.read().isNotEmpty() && !scene.dated("paid") }

            val later = device.restarted()
            scene.server.refused = emptySet()
            scene.server.refusedUpdates = setOf("booked")
            val restarted = TicketScene(backgroundScope, later)
            assertEquals(false, restarted.dated("paid"), "It waits with the delete")
            restarted.services.resumeOutbox()

            assertEquals(listOf(chosen), restarted.services.dates.kept[paid])
        }

    @Test
    fun aDeletedSelectionStaysAway() =
        runTest {
            val scene = answered(backgroundScope)
            val page = scene.upcomingPage(backgroundScope)

            assertNotNull(scene.offer(MailAction.Trash, "booked", "again", list = page)).run()
            scene.await { scene.mailboxes("again") == """{"t":true}""" }
            scene.await { scene.mailboxes("booked") == """{"t":true}""" }
            scene.load(page)

            assertEquals(listOf("m1"), scene.conversations(page))
        }

    @Test
    fun deletingInTheInboxKeepsTheDate() =
        runTest {
            val scene = answered(backgroundScope)

            assertNotNull(scene.offer(MailAction.Trash, "again")).run()
            scene.await { scene.mailboxes("again") == """{"t":true}""" }

            assertEquals(true, scene.dated("old"))
            assertEquals(ALL, scene.conversations(scene.upcomingPage(backgroundScope)))
        }

    private companion object {
        val ALL = listOf("old", "m1", "paid")
    }
}
