package com.otusfoss.mail.app

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.core.storage.StringMapStore
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.domain.DateDecision
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.MailDateStore
import com.otusfoss.mail.core.dates.domain.SavedDate
import com.otusfoss.mail.core.mail.putObject
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.testing.adaLogins
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.UtcOffset
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class DateDecisionStoreTest {
    private var writes = 0

    /** Once set, each write notes in [onMain] whether it ran on the main thread. */
    private var writtenOnMain: (() -> Boolean)? = null
    private val onMain = mutableListOf<Boolean>()
    private val memory = InMemoryStringMapStore()
    private val counted =
        object : StringMapStore by memory {
            override fun write(values: Map<String, String>) {
                writes++
                writtenOnMain?.let { onMain += it() }
                memory.write(values)
            }
        }
    private val store = DeviceStore(counted, MailDateStore)

    private val concert =
        MailDate(
            DateKind.Event,
            LocalDate(2027, 3, 12),
            LocalTime(20, 0),
            UtcOffset(hours = 1),
            minutes = 180,
            title = "The Paper Lanterns",
            booking = "X1|hall",
            source = DateSource.Booking,
        )
    private val bill =
        MailDate(DateKind.Due, LocalDate(2027, 1, 29), source = DateSource.Words("due 29.01.2027", 4, 14))

    private fun decision(until: String) = DateDecision(listOf(bill), LocalDate.parse(until))

    @Test
    fun aDecisionReadsBackAsItWasWritten() {
        val decisions =
            mapOf(
                MessageKey("ada", "e1") to DateDecision(listOf(concert, bill), LocalDate(2027, 3, 12)),
                MessageKey("ada", "removed") to DateDecision(emptyList(), LocalDate(2027, 3, 12)),
                MessageKey("a login\nwith a line break", "e1") to decision("2027-03-12"),
            )

        store.write(decisions)

        assertEquals(decisions, DeviceStore(memory, MailDateStore).read())
    }

    @Test
    fun aDecisionALaterReleaseAddedFieldsToStillReads() {
        memory.write(mapOf("ada\ne1" to """{"dates":[],"until":"2027-03-12","snoozed":"2027-03-11"}"""))

        assertEquals(DateDecision(emptyList(), LocalDate(2027, 3, 12)), store.read().values.single())
    }

    @Test
    fun aSavedEventReadsBackAndADecisionWrittenBeforeThereWereAnyReadsAsItDid() {
        val saved = DateDecision(null, LocalDate(2027, 3, 12), events = listOf(SavedDate("abc", concert)))
        store.write(mapOf(MessageKey("ada", "e1") to saved))
        assertEquals(saved, DeviceStore(memory, MailDateStore).read().values.single())

        memory.write(mapOf("ada\ne1" to """{"dates":[],"until":"2027-03-12"}"""))

        assertEquals(DateDecision(emptyList(), LocalDate(2027, 3, 12)), store.read().values.single())
    }

    @Test
    fun aRemovedAccountLeavesNoDecisionAndTheStoreIsWrittenOnTheMainThread() =
        runTest {
            store.write(
                mapOf(
                    MessageKey("ada", "e1") to decision("2027-01-29"),
                    MessageKey("bob", "e1") to decision("2027-01-29"),
                ),
            )
            val main = MarkedDispatcher()
            writtenOnMain = { main.running }
            val services = MailServices(adaLogins(), stores = MailDeviceStores(dates = store), main = main)

            services.accounts.remove("ada")

            assertEquals(setOf(MessageKey("bob", "e1")), store.read().keys)
            assertEquals(listOf(true), onMain)
        }

    @Test
    fun theStartUpTrimDropsDecisionsNinetyDaysAfterTheirLastDay() =
        runTest {
            val now = Instant.parse("2027-06-01T12:00:00Z")
            store.write(
                mapOf(
                    MessageKey("ada", "old") to decision("2027-03-01"),
                    MessageKey("ada", "kept") to decision("2027-03-05"),
                ),
            )
            writes = 0
            val services = MailServices(stores = MailDeviceStores(dates = store), main = Dispatchers.Unconfined)

            services.trimCache(now)
            services.trimCache(now)

            assertEquals(setOf(MessageKey("ada", "kept")), store.read().keys)
            assertEquals(1, writes, "A trim with nothing to drop writes nothing")
        }

    @Test
    fun aDecisionStaysWhileTheDeviceHasARecordOfItsMail() =
        runTest {
            val mail = MessageKey("ada", "e1")
            store.write(mapOf(mail to DateDecision(emptyList(), LocalDate(2027, 3, 12))))
            val cache = InMemoryMailCache()
            // A newer finder read a day a year later in the mail whose date the user removed.
            val reread = bill.copy(day = LocalDate(2028, 3, 12))
            val record = DateRecord(1, 0, "example.ch", FoundDates(listOf(reread)))
            val recordKeptFrom = Instant.parse("2028-03-13T00:00:00Z").toEpochMilliseconds()
            cache.write("ada") {
                putObject(CacheKind.Dates, "e1", DateRecord.serializer(), record, recordKeptFrom)
            }
            val services =
                MailServices(stores = MailDeviceStores(cache = cache, dates = store), main = Dispatchers.Unconfined)

            services.trimCache(Instant.parse("2027-12-01T12:00:00Z"))

            assertEquals(setOf(mail), store.read().keys)

            services.trimCache(Instant.parse("2028-07-01T12:00:00Z"))

            assertEquals(emptySet(), store.read().keys)
        }

    /** Stands for the main thread: [running] is true while something runs on it. */
    private class MarkedDispatcher : CoroutineDispatcher() {
        var running = false

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) {
            running = true
            try {
                block.run()
            } finally {
                running = false
            }
        }
    }
}
