package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.avatar.PublicSuffixDomainResolver
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.domain.DATE_FINDER_VERSION
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.mail.putObject
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.messages.data.receivedMillis
import com.otusfoss.mail.testing.ADA_LOGIN
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes

class DateRecordsTest {
    private val cache = InMemoryMailCache()
    private val records = dateRecords(cache)

    private fun DateRecord.days() = found.dates.map { "${it.kind} ${it.day}" }

    @Test
    fun aVerifiedSendersDatesAreReadAndSaved() =
        runTest {
            val read = records.read(cache, "ada", listOf(shopMail()))

            val record = read.getValue("m1")
            assertEquals(DATE_FINDER_VERSION, record.version)
            assertEquals("example.ch", record.sender)
            assertEquals(listOf("Due 2027-01-29"), record.days())
            assertEquals(shopMail().receivedMillis, record.arrived)
            assertEquals(read, records.saved("ada"))
        }

    @Test
    fun anUnverifiedSenderGivesNoDateButKeepsHowLongACodeWorks() =
        runTest {
            val emails =
                listOf(
                    shopMail("due", verified = false),
                    shopMail("code", CODE, verified = false, subject = "Sign in"),
                )

            val read = records.read(cache, "ada", emails)

            assertEquals(FoundDates(), read.getValue("due").found)
            assertNull(read.getValue("due").sender)
            assertEquals(FoundDates(codeLifetime = 10.minutes), read.getValue("code").found)
            assertNull(read.getValue("code").sender)
            assertEquals(read, records.saved("ada"))
        }

    @Test
    fun aMailWithNothingInItStillGetsARecordSoItIsReadOnce() =
        runTest {
            val read = records.read(cache, "ada", listOf(shopMail(text = "See you soon.", subject = "Hello")))

            assertEquals(FoundDates(), read.getValue("m1").found)
            assertEquals(setOf("m1"), cache.records().keys)
        }

    @Test
    fun anOlderBodyTakesItsSenderAndSubjectFromTheRow() =
        runTest {
            val body = shopMail().copy(from = null, subject = null, authenticationResults = null)
            cache.saveRow(shopMail())

            val record = records.read(cache, "ada", listOf(body)).getValue("m1")

            assertEquals("example.ch", record.sender)
            assertEquals(listOf("Due 2027-01-29"), record.days())
        }

    @Test
    fun anOlderBodyWithoutARowGetsNoRecordSoALaterRunReadsIt() =
        runTest {
            val body = shopMail().copy(from = null, authenticationResults = null)

            assertEquals(emptyMap(), records.read(cache, "ada", listOf(body)))
            assertEquals(emptyMap(), cache.records())
        }

    @Test
    fun aMailWhoseDateDoesNotReadGetsNoRecord() =
        runTest {
            val email = shopMail().copy(receivedAt = "yesterday")

            assertEquals(emptyMap(), records.read(cache, "ada", listOf(email)))
        }

    @Test
    fun aLoginWhoseServerIsUnknownGivesNoRecord() =
        runTest {
            val unknown = dateRecords(cache, login = { null })

            assertEquals(emptyMap(), unknown.read(cache, "ada", listOf(shopMail())))
            assertEquals(emptyMap(), cache.records())
        }

    @Test
    fun aServerDomainTheSuffixListCannotTellGivesNoRecord() =
        runTest {
            val unlisted = dateRecords(cache, ServerSites(PublicSuffixDomainResolver { error("No list") }))

            assertEquals(emptyMap(), unlisted.read(cache, "ada", listOf(shopMail())))
            assertEquals(emptyMap(), cache.records())
        }

    @Test
    fun aRowSavedBeforeAuthenticationResultsGivesNoRecordUntilItHasThem() =
        runTest {
            val body = shopMail().copy(from = null, authenticationResults = null)
            cache.saveRow(shopMail().copy(authenticationResults = null))

            assertEquals(emptyMap(), records.read(cache, "ada", listOf(body)))
            cache.saveRow(shopMail())

            assertEquals(setOf("m1"), records.read(cache, "ada", listOf(body)).keys)
        }

    @Test
    fun aServerThatSentNoAuthenticationResultsGivesARecordWithoutDates() =
        runTest {
            val read = records.read(cache, "ada", listOf(shopMail().copy(authenticationResults = emptyList())))

            assertEquals(FoundDates(), read.getValue("m1").found)
            assertNull(read.getValue("m1").sender)
        }

    @Test
    fun readingTheMissingOnesReadsEachBodyOnce() =
        runTest {
            cache.saveBodies(shopMail("one"), shopMail("two"))
            val batches = mutableListOf<Set<String>>()

            records.readMissing("ada") { batches += it.keys }
            records.readMissing("ada") { batches += it.keys }

            assertEquals(listOf(setOf("one", "two")), batches)
        }

    @Test
    fun theMissingOnesComeFiveAtATimeNewestFirst() =
        runTest {
            val emails = (1..12).map { shopMail("m$it").copy(receivedAt = "2027-01-04T12:${10 + it}:00Z") }
            cache.saveBodies(*emails.toTypedArray())
            val batches = mutableListOf<List<String>>()

            records.readMissing("ada") { batches += it.keys.toList() }

            assertEquals(listOf(5, 5, 2), batches.map { it.size })
            assertEquals((12 downTo 8).map { "m$it" }.toSet(), batches.first().toSet())
        }

    @Test
    fun aNewerFinderReadsAgainWhatIsStillOnTheDevice() =
        runTest {
            val old = DateRecord(version = DATE_FINDER_VERSION - 1, arrived = 0, sender = "old.example.ch")
            cache.saveBodies(shopMail("kept"))
            cache.write("ada") {
                listOf("kept", "gone").forEach { putObject(CacheKind.Dates, it, DateRecord.serializer(), old) }
            }

            records.readMissing("ada") {}

            val saved = assertNotNull(records.saved("ada"))
            assertEquals(DATE_FINDER_VERSION, saved.getValue("kept").version)
            assertEquals(listOf("Due 2027-01-29"), saved.getValue("kept").days())
            assertEquals(old, saved.getValue("gone"), "Without its body the old record stays")
        }

    @Test
    fun aMailThatGetsNoRecordIsTriedOnceByEachProcess() =
        runTest {
            cache.saveBodies(shopMail().copy(from = null, authenticationResults = null))
            records.readMissing("ada") {}
            cache.saveRow(shopMail())
            records.readMissing("ada") {}
            assertEquals(emptyMap(), cache.records(), "Not read again")

            dateRecords(cache).readMissing("ada") {}

            assertEquals(setOf("m1"), cache.records().keys)
        }

    @Test
    fun aMailIsNotGivenUpWhileTheServerIsUnknown() =
        runTest {
            var login: JmapLogin? = null
            val records = dateRecords(cache, login = { login })
            cache.saveBodies(shopMail())
            records.readMissing("ada") {}

            login = ADA_LOGIN
            records.readMissing("ada") {}

            assertEquals(setOf("m1"), cache.records().keys)
        }

    @Test
    fun aCacheThatCannotBeReadEndsTheWorkQuietly() =
        runTest {
            val broken = BrokenCache(readsFail = true)
            var found = false

            assertNull(dateRecords(broken).saved("ada"))
            dateRecords(broken).readMissing("ada") { found = true }

            assertEquals(false, found)
        }

    @Test
    fun aCacheThatCannotBeWrittenStillShowsWhatWasRead() =
        runTest {
            val broken = BrokenCache(writesFail = true)

            val read = dateRecords(broken).read(broken, "ada", listOf(shopMail()))

            assertEquals(listOf("Due 2027-01-29"), read.getValue("m1").days())
        }

    @Test
    fun aRowThatCannotBeReadLeavesTheOtherMailsRead() =
        runTest {
            val broken = BrokenCache(readsFail = true)
            val older = shopMail("old").copy(from = null, authenticationResults = null)

            val read = dateRecords(broken).read(broken, "ada", listOf(older, shopMail("new")))

            assertEquals(setOf("new"), read.keys)
        }

    @Test
    fun anAccountsRecordsStayApart() =
        runTest {
            records.read(cache, "ada", listOf(shopMail()))

            assertEquals(emptyMap(), records.saved("bob"))
            assertEquals(setOf("m1"), records.saved("ada")?.keys)
        }

    @Test
    fun datesAreFoundWithThePriorityOfWhoeverAsks() =
        runTest {
            val places = mutableListOf<CoroutineContext?>()

            suspend fun read(id: String) =
                InMemoryMailCache().let { cache ->
                    dateRecords(cache).read(cache, "ada", listOf(shopMail(id))) {
                        places += currentCoroutineContext()[ContinuationInterceptor]
                    }
                }
            withContext(CpuScheduler.shared.on(WorkPriority.High)) { read("opened") }
            read("ahead")

            val scheduler = CpuScheduler.shared
            assertEquals(
                listOf<CoroutineContext?>(scheduler.on(WorkPriority.High), scheduler.on(WorkPriority.Low)),
                places,
            )
        }
}
