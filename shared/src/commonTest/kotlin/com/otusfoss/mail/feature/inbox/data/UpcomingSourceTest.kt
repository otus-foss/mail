package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.dates.presentation.putAwayTickets
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.within
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.InboxStorageException
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.SearchableMail
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeListDates
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.at
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The record of a [kind] on [day] of March 2027, at [hour] when it has one. */
private fun dated(
    day: Int,
    kind: DateKind = DateKind.Due,
    hour: Int? = null,
    year: Int = 2027,
) = record(0, MailDate(kind, LocalDate(year, 3, day), hour?.let { LocalTime(it, 0) }, source = DateSource.Booking))

/** The Upcoming page: every conversation with a date still coming, soonest first. */
class UpcomingSourceTest {
    private val server = FakeMailServer(TICKET_FOLDERS, emailAt("m1", 9))
    private val cache = InMemoryMailCache()
    private var today = TICKET_DAY
    private lateinit var dates: FakeListDates

    private fun upcoming(
        vararg records: Pair<String, DateRecord>,
        logins: List<JmapLogin> = emptyList(),
    ): UpcomingSource {
        dates = FakeListDates { add(ADA_LOGIN.id, records.toMap()) }
        val plain = server.source(adaLogins(*logins.toTypedArray()), cache)
        return UpcomingSource(plain, dates, { FOLDERS_BY_ID }, { today }) { TimeZone.UTC }
    }

    private suspend fun UpcomingSource.page(query: MailQuery = MailQuery()) =
        messages(MailScope.Upcoming, query).messages

    private suspend fun UpcomingSource.ids(query: MailQuery = MailQuery()) = page(query).map { it.emailId }

    private fun mail(
        id: String,
        box: String,
        hour: Int = 2,
    ) = server.add(emailAt(id, hour, box))

    @Test
    fun foldersTheCacheCannotReadShowAsAStorageProblem() =
        runTest {
            val source = upcoming("m1" to dated(12))
            val locked =
                UpcomingSource(
                    server.source(adaLogins(), cache),
                    dates,
                    { throw CacheStorageException(IllegalStateException("busy"), transient = true) },
                    { today },
                ) { TimeZone.UTC }

            assertEquals(listOf("m1"), source.ids())
            assertFailsWith<InboxStorageException> { locked.ids() }
        }

    @Test
    fun everyKindStandsSoonestFirstFromEveryFolderThatCounts() =
        runTest {
            mail("filed", "z")
            mail("own", "r")
            mail("next", "a")
            mail("late", "z")
            val source =
                upcoming(
                    "m1" to dated(12),
                    "filed" to dated(10, DateKind.Renewal),
                    "own" to dated(10, DateKind.Event, hour = 7),
                    "next" to dated(11, DateKind.TrialEnd),
                    "late" to dated(10, DateKind.Event, year = 2028),
                )

            val rows = source.page()

            assertEquals(listOf("filed", "own", "next", "m1", "late"), rows.map { it.emailId })
            assertEquals(true, rows.all { it.placedBy?.upcoming == true && !it.placedBy.dated })
            assertEquals(rows, SearchableMail(rows).matching(InboxSearch()), "A search keeps the order")
        }

    @Test
    fun onOneDayADateWithoutATimeIsFirstAndEqualOnesStandAsTheyArrived() =
        runTest {
            mail("first", "a", hour = 3)
            mail("second", "a", hour = 4)
            mail("midnight", "a", hour = 5)
            val source =
                upcoming(
                    "m1" to dated(10, DateKind.Event, hour = 8),
                    "first" to dated(10),
                    "second" to dated(10),
                    "midnight" to dated(10, DateKind.Event, hour = 0),
                )

            val rows = source.page()

            assertEquals(listOf("second", "first", "midnight", "m1"), rows.map { it.emailId })
            assertEquals(rows, SearchableMail(rows).matching(InboxSearch()))
        }

    @Test
    fun dayBeforeTodayTrashSpamAndSentAreLeftOut() =
        runTest {
            mail("past", "a")
            mail("binned", "t")
            mail("spam", "j")
            mail("sent", "s")
            val source =
                upcoming(
                    "m1" to dated(10),
                    "past" to dated(9),
                    "binned" to dated(11),
                    "spam" to dated(11),
                    "sent" to dated(11),
                )

            assertEquals(listOf("m1"), source.ids())
            today = LocalDate(2027, 3, 11)
            assertEquals(emptyList(), source.ids())
        }

    @Test
    fun aConversationStandsOnceAtTheDateItsLineShows() =
        runTest {
            server.add(emailAt("m2", 10).replace("t-m2", "t-m1"))
            mail("other", "a")
            val source = upcoming("m1" to dated(20, DateKind.Renewal), "m2" to dated(9), "other" to dated(15))

            val rows = source.page()

            assertEquals(listOf("other", "m2"), rows.map { it.emailId }, "The row is the newest mail's")
            assertEquals(2, rows.last().conversation?.messageCount)
            assertEquals(
                LocalDate(2027, 3, 20),
                rows
                    .last()
                    .placedBy
                    ?.at
                    ?.date,
            )
        }

    @Test
    fun aDueDateChangedToADayThatIsOverTakesTheConversationOff() =
        runTest {
            server.add(emailAt("m2", 10).replace("t-m2", "t-m1"))

            assertEquals(emptyList(), upcoming("m1" to dated(20), "m2" to dated(9)).ids())
        }

    @Test
    fun aTicketPutAwayStaysUntilItsDayIsOver() =
        runTest {
            val source = upcoming("m1" to dated(10, DateKind.Event, hour = 8))
            val row = source.page().single()

            dates.kept.putAwayTickets(row, TICKET_DAY)

            assertEquals(listOf("m1"), source.ids())
        }

    @Test
    fun aRemovedDateTakesItsRowOffAndAChangedOneMovesIt() =
        runTest {
            mail("other", "a")
            val source = upcoming("m1" to dated(10), "other" to dated(11))
            assertEquals(listOf("m1", "other"), source.ids())
            val key = MessageKey(ADA_LOGIN.id, "m1")
            val date = dates.kept[key].single()

            dates.kept.change(key, date, date.copy(day = LocalDate(2027, 3, 12)))
            assertEquals(listOf("other", "m1"), source.ids())

            val undo = dates.kept.remove(key)
            assertEquals(listOf("other"), source.cached(MailScope.Upcoming, MailQuery()).emailIds())
            undo()
            assertEquals(listOf("other", "m1"), source.ids())
        }

    @Test
    fun mailTrashedOrDeletedElsewhereLeavesOnTheNextLoad() =
        runTest {
            mail("other", "a")
            mail("third", "a")
            val source = upcoming("m1" to dated(10), "other" to dated(11), "third" to dated(12))
            assertEquals(listOf("m1", "other", "third"), source.ids())

            server.update("m1") { it.at("mailboxIds/a", JsonNull).at("mailboxIds/t", JsonPrimitive(true)) }
            server.destroy("other")

            assertEquals(listOf("third"), source.ids())
            assertEquals(setOf(MessageKey(ADA_LOGIN.id, "other")), dates.gone)
        }

    @Test
    fun anAccountOutOfReachKeepsItsRowsAndIsNamed() =
        runTest {
            val source = upcoming("m1" to dated(10))
            source.ids()
            server.down = true

            val snapshot = source.messages(MailScope.Upcoming, MailQuery())

            assertEquals(listOf("m1"), snapshot.emailIds())
            assertEquals(listOf("Ada"), snapshot.unavailable.map { it.name })
            assertEquals(emptySet(), dates.gone)
        }

    @Test
    fun theRowsOfTwoAccountsStandTogether() =
        runTest {
            val work = JmapLogin("work", ADA_LOGIN.sessionUrl, ADA_LOGIN.username, "Work")
            mail("other", "a")
            val source = upcoming("m1" to dated(12), logins = listOf(work))
            dates.kept.add("work", mapOf("other" to dated(11)))

            val rows = source.page()

            assertEquals(listOf("work" to "other", "ada" to "m1"), rows.map { it.location.accountId to it.emailId })
            assertEquals(listOf("other"), rows.within(MailScopeChoice.Account("work")).map { it.emailId })
        }

    @Test
    fun aSearchNarrowsTheRowsOfThePage() =
        runTest {
            server.add(emailAt("power", 2).replace("\"Hi\"", "\"Stromrechnung\""))
            val rows = upcoming("m1" to dated(10), "power" to dated(11)).page()

            val found = SearchableMail(rows).matching(InboxSearch(query = "strom"))

            assertEquals(listOf("power"), found.map { it.emailId })
        }

    @Test
    fun filtersNarrowThePageAndOtherListsPassThrough() =
        runTest {
            val source = upcoming("m1" to dated(10))

            assertEquals(listOf("m1"), source.ids(MailQuery(InboxFilters(status = ReadStatus.Unread))))
            val attached = InboxFilters().with(QuickFacet.Attachments, on = true)
            assertEquals(emptyList(), source.ids(MailQuery(attached)))
            assertEquals(1L, source.count(MailScope.Upcoming, MailQuery()))
            assertEquals(listOf("m1"), source.messages(MailScope.Inbox, MailQuery()).emailIds())
        }
}
