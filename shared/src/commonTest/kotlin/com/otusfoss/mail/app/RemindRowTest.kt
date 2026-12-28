package com.otusfoss.mail.app

import com.otusfoss.mail.core.dates.domain.DATE_FINDER_VERSION
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.Withdrawal
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.emailAt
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Remind me sheet opened from a list reads the row as the list has it now. */
@OptIn(ExperimentalCoroutinesApi::class)
class RemindRowTest {
    // A JVM test has no main thread, which the app's long-running work asks for.
    @BeforeTest
    fun setMain() = Dispatchers.setMain(Dispatchers.Unconfined)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    @Test
    fun mailInAFolderBelowTrashOffersNoReminder() =
        runTest {
            val folders =
                """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "t", "name": "Trash", "role": "trash"},
                {"id": "u", "name": "Old", "parentId": "t"}"""
            val scene = TicketScene(backgroundScope, TicketDevice(FakeMailServer(folders, emailAt("m1", 9))))
            scene.open("m1")
            val reminders =
                assertNotNull(
                    scene.states.list
                        .messageActions(scene.feed)
                        .reminders,
                )
            val row = scene.row("m1")

            assertTrue(reminders.can(row))
            assertFalse(reminders.can(row.copy(location = row.location.copy(mailboxId = "u"))))
        }

    @Test
    fun theDayBeforeGoesWhenAMailThatArrivesSaysTheBillIsPaid() =
        runTest {
            val scene = TicketScene(backgroundScope)
            scene.services.dates.kept
                .add("ada", mapOf("m2" to scene.bill()))
            scene.open()
            val reminders =
                assertNotNull(
                    scene.states.list
                        .messageActions(scene.feed)
                        .reminders,
                )
            reminders.choose(listOf(scene.row("m2")), null) {}
            val sheet = assertNotNull(scene.states.list.reminders.choice.request)
            assertNotNull(sheet.first(), "The day before the bill is due")

            scene.reply("paid-up", to = "m2")
            scene.services.dates.kept
                .add("ada", mapOf("paid-up" to settled()))
            scene.feed.refresh()
            scene.await { !scene.feed.loading && "paid-up" in scene.ids() }

            assertNull(sheet.first())
        }

    /** A bill due some days from now. */
    private fun TicketScene.bill(): DateRecord {
        val day = services.clock.today.plus(DUE_IN, DateTimeUnit.DAY)
        return record(0, MailDate(DateKind.Due, day, source = DateSource.Booking))
    }

    private fun settled() =
        DateRecord(DATE_FINDER_VERSION, 1, null, FoundDates(withdrawals = listOf(Withdrawal(DateKind.Due))))

    private companion object {
        const val DUE_IN = 5
    }
}
