package com.otusfoss.mail.app

import com.otusfoss.mail.core.dates.domain.movedTo
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.settings.domain.InboxContents
import com.otusfoss.mail.core.settings.domain.ListBehavior
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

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
    fun deletingAReplyKeepsTheArchivedTicketOfItsConversationOffTheTop() =
        runTest {
            aBinnedReplyPutsTheTicketAway(MailAction.Trash, "t", "Email deleted")
        }

    @Test
    fun markingAReplyAsSpamDoesTheSame() =
        runTest {
            aBinnedReplyPutsTheTicketAway(MailAction.Spam, "j", "Email marked as spam")
        }

    private suspend fun kotlinx.coroutines.test.TestScope.aBinnedReplyPutsTheTicketAway(
        action: MailAction,
        bin: String,
        toast: String,
    ) {
        val scene = TicketScene(backgroundScope)
        scene.reply("re", to = "old")
        scene.open("re", "m1", "paid", "m2")

        assertNotNull(scene.offer(action, "re")).run()

        scene.shows("m1", "paid", "m2")
        scene.await { scene.mailboxes("re") == """{"$bin":true}""" }
        assertEquals(listOf(toast), scene.toasts())
        assertNotNull(scene.putAway("old"), "The mail that stays")
        assertNull(scene.putAway("re"), "A binned mail needs no decision")

        scene.undo()

        scene.shows("re", "m1", "paid", "m2")
        assertNull(scene.putAway("old"))
    }

    @Test
    fun aRefusedDeleteKeepsTheConversationOnTop() =
        runTest {
            val scene = TicketScene(backgroundScope)
            scene.reply("re", to = "old")
            scene.open("re", "m1")
            scene.server.refusedUpdates = setOf("re")

            assertNotNull(scene.offer(MailAction.Trash, "re")).run()

            scene.await { scene.feed.notice != null && scene.ids().take(2) == listOf("re", "m1") }
            assertNull(scene.putAway("old"))
        }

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

    @Test
    fun archiveTakesAnArchivedTicketOffTheTopWhenTheInboxShowsTheArchive() =
        runTest {
            val contents = InboxContents(archive = true)
            val scene =
                TicketScene(
                    backgroundScope,
                    behavior = MailBehaviorState(initial = MailBehavior(list = ListBehavior(inbox = contents))),
                )
            scene.open("old", "m1", "paid", "m2")

            assertNotNull(scene.offer(MailAction.Archive, "old"), "Offered for a mail already archived").run()

            scene.shows("m1", "paid", "m2", "old")
            assertEquals(listOf("Email archived"), scene.toasts())
            assertEquals("""{"z":true}""", scene.mailboxes("old"))

            scene.undo()

            scene.shows("old", "m1", "paid", "m2")
        }

    @Test
    fun takingAMailOutOfReadLaterBringsItsTicketBack() =
        runTest {
            val scene =
                TicketScene(backgroundScope, behavior = MailBehaviorState(initial = MailBehavior().withReadLater(true)))
            scene.open("old", "m1", "paid", "m2")
            val actions = scene.states.list.messageActions(scene.feed)

            assertNotNull(actions.readLater(scene.row("m1"))).apply()
            scene.shows("old", "paid", "m1", "m2")
            scene.await { scene.mailboxes("m1") == """{"a":true,"l":true}""" }

            assertNotNull(actions.readLater(scene.row("m1"))).apply()

            scene.shows("old", "m1", "paid", "m2")
            assertNull(scene.putAway("m1"))
            assertEquals(emptyList(), scene.toasts(), "No toast for either")
        }

    @Test
    fun theReadLaterPageBringsTheTicketBackTooAndOnlyOnceTheServerKeepsIt() =
        runTest {
            val scene =
                TicketScene(backgroundScope, behavior = MailBehaviorState(initial = MailBehavior().withReadLater(true)))
            scene.open("old", "m1", "paid", "m2")
            assertNotNull(
                scene.states.list
                    .messageActions(scene.feed)
                    .readLater(scene.row("m1")),
            ).apply()
            scene.await { scene.mailboxes("m1") == """{"a":true,"l":true}""" }
            val later = scene.search(MailScope.Folder("ada", "l"))
            later.refresh()
            scene.await { "m1" in scene.ids(later) }
            val actions = scene.states.list.messageActions(later)

            scene.server.refusedUpdates = setOf("m1")
            assertNotNull(actions.readLater(scene.row("m1", later))).apply()
            scene.await { later.notice != null && "m1" in scene.ids(later) }
            assertNotNull(scene.putAway("m1"), "A refused removal changes nothing")

            scene.server.refusedUpdates = emptySet()
            assertNotNull(actions.readLater(scene.row("m1", later))).apply()

            scene.shows("old", "m1", "paid", "m2")
            assertNull(scene.putAway("m1"))
        }

    @Test
    fun aTrashRowDoesNotKeepTheTicketOfItsConversationOffTheTop() =
        runTest {
            val contents = InboxContents(trash = true)
            val scene =
                TicketScene(
                    backgroundScope,
                    behavior = MailBehaviorState(initial = MailBehavior(list = ListBehavior(inbox = contents))),
                )
            scene.reply("re", to = "old", box = "t")

            scene.open("old", "m1", "paid")

            assertEquals(listOf("old", "m1", "paid", "m2"), scene.ids(), "The conversation shows once")
        }

    @Test
    fun aChangedDateComesUpAgainThoughAnotherMailOfTheConversationNamesItToo() =
        runTest {
            val scene = TicketScene(backgroundScope)
            scene.reply("re", to = "old")
            val dates = scene.services.dates.kept
            dates.add("ada", mapOf("re" to scene.event(0, 7)))
            scene.open("re", "m1", "paid", "m2")
            assertNotNull(scene.offer(MailAction.Archive, "re")).run()
            scene.shows("m1", "paid", "m2")
            scene.await { scene.mailboxes("re") == """{"z":true}""" }
            // A load that started while the move was being saved still leaves the row out.
            scene.feed.refresh()
            scene.await { !scene.feed.loading }
            val reply = MessageKey("ada", "re")
            val named = dates[reply].single()

            dates.change(reply, named, named.movedTo(named.day, LocalTime(20, 0), TimeZone.UTC))

            scene.shows("m1", "re", "paid", "m2")
        }
}
