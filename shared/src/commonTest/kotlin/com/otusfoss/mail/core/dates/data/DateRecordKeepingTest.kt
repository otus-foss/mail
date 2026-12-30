package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.AccountMailCache
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.TrimCutoffs
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.testing.ADA_LOGIN
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How long a record stays, and what an account that goes during a read leaves. */
@OptIn(ExperimentalCoroutinesApi::class)
class DateRecordKeepingTest {
    private val cache = InMemoryMailCache()

    private fun millisAt(day: String) =
        LocalDate.parse(day).atStartOfDayIn(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    /** The ids still kept once a trim drops everything older than the start of [day]. */
    private suspend fun keptAfterTrimming(day: String): Set<String> {
        cache.trim(CacheKind.Dates, TrimCutoffs(millisAt(day)))
        return cache.records().keys
    }

    private suspend fun read(vararg texts: Pair<String, String>) {
        dateRecords(cache).read(cache, "ada", texts.map { (id, text) -> shopMail(id, text) })
    }

    @Test
    fun aRecordWithADateStaysAsLongAsAnOlderDateItSpeaksForCouldBeAhead() =
        runTest {
            read("due" to BILL)

            assertEquals(setOf("due"), keptAfterTrimming("2031-12-01"), "its own day is long over")
            assertEquals(emptySet(), keptAfterTrimming("2032-02-01"))
        }

    @Test
    fun aRecordWithNoDateGoesByItsArrival() =
        runTest {
            read("empty" to "See you soon.")

            assertEquals(setOf("empty"), keptAfterTrimming("2027-01-04"))
            assertEquals(emptySet(), keptAfterTrimming("2027-01-06"))
        }

    @Test
    fun aRecordStaysWhileTheServerIsStillToReadItsFile() =
        runTest {
            val file = EmailBodyPart("2", "ticket.ics", "text/calendar", "b1", 900)
            val ticket = shopMail("ticket", "See you there.").copy(attachments = listOf(file))
            dateRecords(cache).read(cache, "ada", listOf(ticket))

            assertEquals(setOf("ticket"), keptAfterTrimming("2027-06-01"))
        }

    @Test
    fun aMailThatCallsABookingOffStaysAsLongAsThatBookingCouldBeAhead() =
        runTest {
            val html =
                concert(
                    "2027-09-12T20:00:00+01:00",
                    ""","reservationStatus":"https://schema.org/ReservationCancelled","reservationNumber":"X1"""",
                )
            dateRecords(cache).read(cache, "ada", listOf(bookingMail("off", html)))
            assertTrue(
                cache
                    .records()
                    .getValue("off")
                    .found.calledOff
                    .isNotEmpty(),
            )

            assertEquals(setOf("off"), keptAfterTrimming("2031-12-01"), "a ticket of 2027 must stay called off")
            assertEquals(emptySet(), keptAfterTrimming("2032-02-01"))
        }

    @Test
    fun aMailThatNamesABookingStaysAsLongAsOneThatCallsItOff() =
        runTest {
            val html = concert("2027-03-12T20:00:00+01:00", ""","reservationNumber":"X1"""")
            dateRecords(cache).read(cache, "ada", listOf(bookingMail("ticket", html)))

            assertEquals(setOf("ticket"), keptAfterTrimming("2031-12-01"), "a mail that moved it must not go first")
            assertEquals(emptySet(), keptAfterTrimming("2032-02-01"))
        }

    @Test
    fun anAccountRemovedDuringAReadLeavesNothing() =
        runTest {
            val shared = AccountMailCache(cache)
            shared.saveBodies(shopMail())
            val login = CompletableDeferred<JmapLogin>()
            val records = dateRecords(shared, login = { login.await() })
            var found = false

            val missing = launch { records.readMissing("ada") { found = true } }
            runCurrent()
            shared.forget("ada")
            login.complete(ADA_LOGIN)
            missing.join()

            assertTrue(missing.isCancelled)
            assertEquals(false, found)
            assertEquals(emptyMap(), cache.records())
        }

    @Test
    fun anAccountRemovedBeforeASaveIsReadKeepsNothing() =
        runTest {
            val shared = AccountMailCache(cache)
            val login = CompletableDeferred<JmapLogin>()
            val records = dateRecords(shared, login = { login.await() })

            val save =
                launch {
                    shared.withAccount("ada") { account -> records.read(account, "ada", listOf(shopMail())) }
                }
            runCurrent()
            shared.forget("ada")
            login.complete(ADA_LOGIN)
            save.join()

            assertTrue(save.isCancelled)
            assertEquals(emptyMap(), cache.records())
        }
}
