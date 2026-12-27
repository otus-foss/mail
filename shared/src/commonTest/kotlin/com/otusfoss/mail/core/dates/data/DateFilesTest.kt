package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.cache.AccountMailCache
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.testing.ParseServer
import com.otusfoss.mail.testing.fileEvent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A ticket shop's mail with a calendar file, which the server knows by [blob]. */
private fun ticketMail(
    id: String = "m1",
    blob: String = "b1",
    verified: Boolean = true,
    size: Long = 900,
    subject: String = "Your tickets",
): EmailObject =
    shopMail(id, "See you there.", verified, subject).copy(
        attachments = listOf(EmailBodyPart("2", "ticket.ics", "text/calendar", blob, size)),
    )

class DateFilesTest {
    private val cache = InMemoryMailCache()
    private val records = dateRecords(cache)
    private val server = ParseServer(mutableMapOf("b1" to fileEvent()))
    private val handed = mutableMapOf<String, DateRecord>()
    private val files = dateFiles(server)

    private var on = true

    private fun dateFiles(on: ParseServer) =
        DateFiles(records, JmapCalendarFiles(on.connections), { this.on }, { _, read -> handed += read }) {
            TimeZone.UTC
        }

    private suspend fun read(vararg mails: EmailObject): Map<String, DateRecord> =
        records.read(cache, "ada", mails.toList()).also { files.note("ada", it) }

    private suspend fun days(id: String = "m1") =
        cache
            .records()
            .getValue(id)
            .found.dates
            .map { it.day.toString() }

    @Test
    fun theServersReadingOfAFileGivesTheMailItsDate() =
        runTest {
            assertTrue(read(ticketMail()).getValue("m1").awaitsFile)

            files.read("ada", listOf("m1"))

            assertEquals(listOf("2027-03-12"), days())
            assertEquals(cache.records(), handed)
            assertEquals(listOf(listOf("b1")), server.requests)
        }

    @Test
    fun anEventTheBookingDataNamesTooStaysOneDateWithTheFilesUid() =
        runTest {
            val booked = bookingMail("m1", concert("2027-03-12T20:00:00+01:00"))
            read(booked.copy(attachments = ticketMail().attachments))

            files.read("ada", listOf("m1"))

            val date =
                cache
                    .records()
                    .getValue("m1")
                    .found.dates
                    .single()
            assertEquals("The Paper Lanterns" to "t-1", date.title to date.uid)
        }

    @Test
    fun aFileIsAskedAboutOnce() =
        runTest {
            read(ticketMail())
            files.read("ada", listOf("m1"))

            files.read("ada", listOf("m1"))
            files.retry()

            assertEquals(1, server.requests.size)
        }

    @Test
    fun anUnverifiedSendersFileAForwardAndAHugeFileAreNotAskedAbout() =
        runTest {
            val read =
                read(
                    ticketMail("unverified", verified = false),
                    ticketMail("forward", subject = "Fwd: Your tickets"),
                    ticketMail("huge", size = 5_000_000),
                )

            files.read("ada", read.keys)
            files.retry()

            read.values.forEach { assertNull(it.file) }
            assertTrue(server.requests.isEmpty())
        }

    @Test
    fun aServerThatCannotReadFilesIsAskedNothing() =
        runTest {
            val without = ParseServer(mutableMapOf(), parses = false)
            read(ticketMail())

            dateFiles(without).read("ada", listOf("m1"))

            assertTrue(without.requests.isEmpty())
            assertTrue(cache.records().getValue("m1").awaitsFile)
        }

    @Test
    fun nothingIsAskedOrKeptOnceTheSwitchIsOff() =
        runTest {
            read(ticketMail())
            on = false
            files.read("ada", listOf("m1"))
            assertTrue(server.requests.isEmpty())

            on = true
            server.answering = { on = false }
            files.read("ada", listOf("m1"))
            assertEquals(1, server.requests.size)
            assertTrue(cache.records().getValue("m1").awaitsFile, "Turned off while the server answered")

            on = true
            server.answering = {}
            files.retry()
            assertEquals(listOf("2027-03-12"), days())
        }

    @Test
    fun aServerOutOfReachIsAskedAgainLater() =
        runTest {
            server.down = true
            read(ticketMail())
            repeat(5) { files.retry() }
            assertTrue(cache.records().getValue("m1").awaitsFile)

            server.down = false
            files.retry()

            assertEquals(listOf("2027-03-12"), days())
        }

    @Test
    fun aFileTheServerCannotReadIsLeftAloneAfterThreeTriesAndHoldsUpNoOther() =
        runTest {
            server.files["b2"] = fileEvent("t-2")
            server.garbled = setOf("b1")
            read(ticketMail(), ticketMail("m2", "b2"))
            repeat(3) { files.retry() }
            val asked = server.requests.size

            repeat(2) { files.retry() }

            assertEquals(listOf("2027-03-12"), days("m2"))
            assertTrue(cache.records().getValue("m1").awaitsFile)
            assertEquals(asked, server.requests.size)
        }

    @Test
    fun anErrorForTheMethodSaysNothingAboutTheFileHoweverOften() =
        runTest {
            server.refused = setOf("b1")
            read(ticketMail())
            repeat(5) { files.retry() }

            server.refused = emptySet()
            files.retry()

            assertEquals(listOf("2027-03-12"), days())
        }

    @Test
    fun aFileThatKillsTheRequestHoldsUpNoneOfElevenOthers() =
        runTest {
            val mails = (1..12).map { ticketMail("m$it", "b$it") }
            mails.indices.forEach { server.files["b${it + 1}"] = fileEvent("t-$it") }
            server.kills = setOf("b1")
            read(*mails.toTypedArray())
            server.down = true
            repeat(5) { files.retry() }
            server.down = false

            repeat(5) { files.retry() }

            assertEquals((2..12).map { "m$it" }.toSet(), handed.filterValues { it.found.dates.isNotEmpty() }.keys)
            server.kills = emptySet()
            files.retry()
            assertEquals(listOf("2027-03-12"), days("m1"))
        }

    @Test
    fun theFilesOfSeveralMailsShareARequest() =
        runTest {
            val mails = (1..7).map { ticketMail("m$it", "b$it") }
            mails.indices.forEach { server.files["b${it + 1}"] = fileEvent("t-$it") }
            read(*mails.toTypedArray())

            files.retry()

            assertEquals(listOf(5, 2), server.requests.map { it.size })
            assertEquals(7, handed.size)
            // docs/network.md states this: a few hundred bytes a file, both ways together.
            println("7 files: ${server.requests.size} requests, ${server.bytes} bytes")
            assertTrue(server.bytes <= 7 * 500, "${server.bytes} bytes")
        }

    @Test
    fun aMailReadAgainKeepsWhatItsFileGaveWithoutAsking() =
        runTest {
            read(ticketMail())
            files.read("ada", listOf("m1"))

            val again = read(ticketMail()).getValue("m1")
            files.retry()

            assertEquals(listOf("2027-03-12"), again.found.dates.map { it.day.toString() })
            assertEquals(1, server.requests.size)
        }

    @Test
    fun aRecordSavedWhileItsFileWaitedIsAskedAboutAfterARestart() =
        runTest {
            read(ticketMail())

            val after = dateFiles(server)
            after.note("ada", checkNotNull(records.saved("ada")))
            after.retry()

            assertEquals(listOf("2027-03-12"), days())
        }

    @Test
    fun aRemovedAccountsFilesAreForgotten() =
        runTest {
            read(ticketMail())

            files.forget("ada")
            files.retry()

            assertTrue(server.requests.isEmpty())
        }

    @Test
    fun aFileWhoseRecordCouldNotBeSavedIsAskedAboutAgain() =
        runTest {
            val broken = BrokenCache(cache)
            val kept = AccountMailCache(broken)
            val records = dateRecords(kept)
            lateinit var files: DateFiles
            files =
                DateFiles(records, JmapCalendarFiles(server.connections), found = { id, read -> files.note(id, read) })
            files.note("ada", records.read(kept, "ada", listOf(ticketMail())))
            broken.nextWriteFails = true

            files.read("ada", listOf("m1"))
            assertTrue(cache.records().getValue("m1").awaitsFile)
            files.retry()

            assertEquals(listOf("2027-03-12"), days())
        }
}
