package com.otusfoss.mail.app

import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.reminders.domain.ReminderReturn
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.notifications.data.Alerts
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.testing.reminder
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
import kotlin.time.Clock

/** Putting a ticket away from the top of the Inbox, as the app wires it. */
@OptIn(ExperimentalCoroutinesApi::class)
class TicketFilingTest {
    // A JVM test has no main thread, which the app's long-running work asks for.
    @BeforeTest
    fun setMain() = Dispatchers.setMain(Dispatchers.Unconfined)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private val all = listOf("old", "m1", "paid", "m2")

    private suspend fun TicketScene.shows(vararg ids: String) = await { ids() == ids.toList() }

    @Test
    fun archivingAnInboxTicketMovesItAndUndoBringsBothBack() =
        runTest {
            val scene = TicketScene(backgroundScope)
            scene.open("old", "m1", "paid", "m2")

            assertNotNull(scene.offer(MailAction.Archive, "m1")).run()

            scene.shows("old", "paid", "m2")
            scene.await { scene.mailboxes("m1") == """{"z":true}""" }
            assertNotNull(scene.putAway("m1"))
            assertEquals(listOf("Email archived"), scene.toasts())

            scene.undo()

            scene.shows("old", "m1", "paid", "m2")
            assertNull(scene.putAway("m1"))
            assertEquals("""{"a":true}""", scene.mailboxes("m1"))
        }

    @Test
    fun aRefusedMoveBringsTheRowBackAndPutsNothingAway() =
        runTest {
            val scene = TicketScene(backgroundScope)
            scene.open("old", "m1")
            scene.server.refusedUpdates = setOf("m1")

            assertNotNull(scene.offer(MailAction.Archive, "m1")).run()

            scene.await { scene.feed.notice != null && scene.ids() == all }
            assertNull(scene.putAway("m1"))
        }

    @Test
    fun aTicketOutsideTheInboxOnlyLeavesTheTop() =
        runTest {
            val scene = TicketScene(backgroundScope)
            scene.open("old", "m1")

            assertNotNull(scene.offer(MailAction.Archive, "old"), "Offered for mail already archived").run()

            scene.shows("m1", "paid", "m2")
            assertEquals(listOf("Email archived"), scene.toasts())
            assertEquals("""{"z":true}""", scene.mailboxes("old"))
            assertEquals(emptyList(), scene.server.calls("Email/set"))

            scene.undo()

            scene.shows("old", "m1", "paid", "m2")
            assertNull(scene.putAway("old"))
        }

    @Test
    fun movingATicketFromItsFolderPutsItAway() =
        runTest {
            val scene = TicketScene(backgroundScope)
            scene.open("old", "m1", "paid")
            val row = scene.row("paid")
            val actions = scene.states.list.messageActions(scene.feed)

            actions.moves.onMove(row, actions.moves.targets(row).first { it.folderId == "w" })

            scene.shows("old", "m1", "m2")
            scene.await { scene.mailboxes("paid") == """{"w":true}""" }
            assertNotNull(scene.putAway("paid"))
            scene.undo()
            scene.shows("old", "m1", "paid", "m2")
        }

    @Test
    fun deletingPutsNothingAwaySoUndoBringsItBackOnTop() =
        runTest {
            val scene = TicketScene(backgroundScope)
            scene.open("old", "m1")

            assertNotNull(scene.offer(MailAction.Trash, "old")).run()
            scene.shows("m1", "paid", "m2")
            assertNull(scene.putAway("old"))
            scene.await { scene.mailboxes("old") == """{"t":true}""" }

            scene.undo()

            scene.shows("old", "m1", "paid", "m2")
        }

    @Test
    fun severalRowsFileWithOneToastAndOneUndo() =
        runTest {
            val scene = TicketScene(backgroundScope)
            scene.open("old", "m1")

            assertNotNull(scene.offer(MailAction.Archive, "old", "m2")).run()

            scene.shows("m1", "paid")
            assertEquals(listOf("2 emails archived"), scene.toasts())

            scene.undo()

            scene.shows("old", "m1", "paid", "m2")
        }

    @Test
    fun filingFromAFolderPageDoesTheUsualOnly() =
        runTest {
            val scene = TicketScene(backgroundScope)
            scene.open("old", "m1")
            val inbox = scene.search(MailScope.Folder("ada", "a"))
            inbox.refresh()
            scene.await { "m1" in scene.ids(inbox) }

            assertNotNull(scene.offer(MailAction.Archive, "m1", list = inbox)).run()
            scene.await { scene.mailboxes("m1") == """{"z":true}""" }
            assertNull(scene.putAway("m1"))
            scene.feed.refresh()

            scene.shows("old", "m1", "paid", "m2")
        }

    @Test
    fun aReminderThatCameBackAndItsTicketEndWithOneArchive() =
        runTest {
            val scene = TicketScene(backgroundScope)
            val reminders = scene.services.reminders.kept
            val back = ReminderReturn(Clock.System.now().toEpochMilliseconds(), inInbox = false, opened = false)
            reminders.set(reminder("old", Clock.System.now()).copy(back = back))
            scene.open("old", "m1")

            assertNotNull(scene.offer(MailAction.Archive, "old")).run()

            scene.shows("m1", "paid", "m2")
            scene.await {
                reminders.all.value
                    .orEmpty()
                    .isEmpty()
            }
            assertEquals(listOf("Email archived"), scene.toasts())

            scene.undo()

            scene.shows("old", "m1", "paid", "m2")
            assertEquals("Reminder", scene.row("old").returnedLine)
        }

    @Test
    fun aReminderThatArchiveEndsTakesItsAlertAlong() =
        runTest {
            val alerts = Alerts()
            val scene = TicketScene(backgroundScope, alerts = alerts)
            val back = ReminderReturn(Clock.System.now().toEpochMilliseconds(), inInbox = false, opened = false)
            scene.services.reminders.kept
                .set(reminder("old", Clock.System.now()).copy(back = back))
            scene.open("old", "m1")

            assertNotNull(scene.offer(MailAction.Archive, "old")).run()

            scene.await { AlertedMail("ada", "old") in alerts.cleared }
        }

    @Test
    fun aTicketPutAwayStaysAwayAfterARestart() =
        runTest {
            val device = TicketDevice()
            val before = TicketScene(backgroundScope, device)
            before.open("old", "m1")
            assertNotNull(before.offer(MailAction.Archive, "old")).run()
            before.shows("m1", "paid", "m2")

            val after = TicketScene(backgroundScope, device)
            after.open("m1", "paid")

            assertEquals(listOf("m1", "paid", "m2"), after.ids())
            assertNotNull(after.services.dates.kept.decisions[MessageKey("ada", "old")])
        }
}
