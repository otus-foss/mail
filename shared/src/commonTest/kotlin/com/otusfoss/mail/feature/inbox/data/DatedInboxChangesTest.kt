package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.listedAt
import com.otusfoss.mail.core.reminders.data.DeviceReminders
import com.otusfoss.mail.core.reminders.domain.ReminderReturn
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.read.data.JmapMessageBodies
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeListDates
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.connections
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.reminder
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** The tickets on top of the Inbox as mail changes, pages load, and reminders hide or return it. */
class DatedInboxChangesTest {
    private val server =
        FakeMailServer(TICKET_FOLDERS, listOf(emailAt("m1", 9), emailAt("m2", 8)).joinToString()).apply {
            add(emailAt("old", 1, "r"))
            add(emailAt("filed", 2, "z"))
        }
    private val records = mutableMapOf<String, DateRecord>("old" to ticket(10), "filed" to ticket(11))
    private val dates = FakeListDates { add(ADA_LOGIN.id, records) }
    private val reminders = DeviceReminders(store = null)
    private var limit = 50
    private var today = TICKET_DAY
    private val plain: JmapMailSource by lazy { server.source(adaLogins(), InMemoryMailCache(), limit) }
    private val source: DatedMailSource by lazy { ticketsOnTop(plain, dates) { today } }
    private val reminded by lazy {
        RemindedMailSource(source, reminders, zone = { TimeZone.UTC }) { MailScope.Inbox }
    }

    private fun key(id: String) = MessageKey(ADA_LOGIN.id, id)

    private suspend fun DatedMailSource.ids() = messages(MailScope.Inbox, MailQuery()).emailIds()

    private fun asksFor(id: String) = server.fetchedIds().count { id in it }

    @Test
    fun aTopRowMovedToTrashOrDeletedElsewhereLeavesWithTheNextLoad() =
        runTest {
            assertEquals(listOf("old", "filed", "m1", "m2"), source.ids())

            server.destroy("filed")
            server.update("old") { JsonObject(it + ("mailboxIds" to buildJsonObject { put("t", true) })) }

            assertEquals(listOf("m1", "m2"), source.ids())
            assertEquals(setOf(key("filed")), dates.gone)
            assertEquals(emptyList(), dates.kept[key("filed")])
            val asked = asksFor("filed")
            source.ids()
            assertEquals(asked, asksFor("filed"), "Gone mail is not asked for again")
        }

    @Test
    fun aTicketTheDeviceHoldsAsksTheServerNothingMore() =
        runTest {
            source.ids()
            val asked = asksFor("old") + asksFor("filed")

            source.ids()

            assertEquals(asked, asksFor("old") + asksFor("filed"))
        }

    @Test
    fun withoutANetworkTheTicketsStayAndNothingIsDropped() =
        runTest {
            val before = source.ids()
            server.down = true

            assertEquals(before, source.cached(MailScope.Inbox, MailQuery()).emailIds())
            assertEquals(emptySet(), dates.gone)
        }

    @Test
    fun theNextLoadFollowsThePhonesDay() =
        runTest {
            assertEquals(listOf("old", "filed", "m1", "m2"), source.ids())

            // Past midnight: today's ticket is over, and tomorrow's is today's.
            today = LocalDate(2027, 3, 11)
            assertEquals(listOf("filed", "m1", "m2"), source.ids())
            // A flight west set the phone back a day and more.
            today = LocalDate(2027, 3, 8)
            assertEquals(listOf("m1", "m2"), source.ids())
        }

    @Test
    fun aTicketOnTopIsAmongTheRowsWhoseBodiesComeAhead() =
        runTest {
            val rows = source.messages(MailScope.Inbox, MailQuery()).messages
            val before = server.fetchedIds().size

            JmapMessageBodies(server.connections(adaLogins()), InMemoryMailCache()).prefetch(rows.take(2))

            assertEquals(listOf("old", "filed"), server.fetchedIds()[before])
        }

    @Test
    fun aTicketOnTopDoesNotMakeTheListLoadedBackToItsDay() =
        runTest {
            limit = 1
            // Came back between the old ticket and the oldest loaded row, so it belongs on a later page.
            reminders.set(returned("filed", hour = 3))
            records.remove("filed")

            val first = reminded.messages(MailScope.Inbox, MailQuery())

            assertEquals(listOf("old", "m1"), first.emailIds())
            assertEquals(true, first.hasMore)
            val all = reminded.more(MailScope.Inbox, MailQuery())
            assertEquals(listOf("old", "m1", "m2", "filed"), all.emailIds())
        }

    @Test
    fun aTicketThatWaitsForAReminderStaysHiddenOnItsDay() =
        runTest {
            reminders.set(waiting("old"))

            assertEquals(listOf("filed", "m1", "m2"), reminded.messages(MailScope.Inbox, MailQuery()).emailIds())
        }

    @Test
    fun aTicketThatCameBackStandsAtTheTicketsPlaceAndSaysReminder() =
        runTest {
            reminders.set(returned("old", hour = 10))

            val top = reminded.messages(MailScope.Inbox, MailQuery()).messages.first()

            assertEquals("old" to "Reminder", top.emailId to top.returnedLine)
            assertEquals("01:00", top.listedAt.time, "It shows when it arrived")
        }

    private fun waiting(id: String) =
        reminder(id, Instant.parse("2026-10-19T10:00:00Z")).copy(setMillis = at(hour = 10))

    private fun returned(
        id: String,
        hour: Int,
    ) = waiting(id).copy(back = ReminderReturn(at(hour), inInbox = false))

    private fun at(hour: Int): Long =
        Instant.parse("2026-10-18T${hour.toString().padStart(2, '0')}:00:00Z").toEpochMilliseconds()
}
