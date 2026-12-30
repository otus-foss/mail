package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import com.otusfoss.mail.feature.inbox.domain.groupRepeatedCodes
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class RowFindingsTest {
    private val start = Instant.parse("2026-12-22T14:00:00Z")
    private val code =
        MailMessage(
            id = "a/code",
            emailId = "code",
            sender = MailSender("Bank", "login@bank.example", brandDomain = "bank.example"),
            to = listOf(MailSender("Ruby Stein", "ruby@example.org")),
            subject = "Your sign-in code",
            preview = "Your sign-in code is 482 913.",
            body = "",
            received = ReceivedAt("2026-12-22", "14:00"),
            arrived = start,
            location = MailLocation("Inbox", "Ruby", "a", mailboxId = "in", mailboxRole = MailboxRole.Inbox),
        )
    private val parcel =
        code.copy(
            id = "a/parcel",
            emailId = "parcel",
            sender = MailSender("Shop", "shop@galaxus.ch", brandDomain = "galaxus.ch"),
            subject = "Shipped",
            preview = "Planzer tracking: 12345.0012345678.",
        )
    private val letter = code.copy(id = "a/letter", emailId = "letter", subject = "Lunch", preview = "On Friday?")
    private val unverified =
        parcel.copy(
            id = "a/fake",
            emailId = "fake",
            sender = MailSender("Shop", "shop@galaxus.ch"),
        )
    private val spam =
        parcel.copy(id = "a/spam", emailId = "spam", location = parcel.location.copy(mailboxRole = MailboxRole.Junk))
    private val filedAsJunk =
        parcel.copy(id = "a/junk", emailId = "junk", location = parcel.location.copy(mailboxIds = setOf("own-junk")))
    private val rows = listOf(code, parcel, letter, unverified, spam, filedAsJunk)

    private fun TestScope.findings(work: CoroutineContext = StandardTestDispatcher(testScheduler)) =
        RowFindings(work = work)

    /** All that a row takes from its text. */
    private fun RowLook.read(row: MailMessage): List<Any?> {
        val code = finding(row).code
        val shipment = previewShipment(row, code)
        return listOf(code?.value, shipment?.number, shipment?.carrier, shipment?.stage, mayHaveShipment(row))
    }

    @Test
    fun aPreparedRowTellsWhatItTellsUnprepared() =
        runTest {
            val junk = mapOf("a" to setOf("own-junk"))
            val prepared = RowLook(junk = junk, findings = findings().apply { prepare(rows) })
            val unprepared = RowLook(junk = junk)
            rows.forEach { assertEquals(unprepared.read(it), prepared.read(it), it.id) }
            assertEquals(
                "482913",
                prepared
                    .finding(code)
                    .code
                    ?.value
                    ?.filter { it.isDigit() },
            )
            assertNotNull(prepared.previewShipment(parcel, null))
            listOf(unverified, spam, filedAsJunk).forEach { assertNull(prepared.previewShipment(it, null), it.id) }
        }

    @Test
    fun repeatedCodesGroupAlikeWithAndWithoutPreparing() =
        runTest {
            val retry = code.copy(id = "a/retry", emailId = "retry", arrived = start + 1.minutes)
            val list = listOf(retry) + rows
            val findings = findings().apply { prepare(list) }
            assertEquals(list.groupRepeatedCodes(), list.groupRepeatedCodes { findings.of(it).code })
            assertEquals(list.size - 1, list.groupRepeatedCodes().size)
        }

    @Test
    fun rowsAreReadOnTheWorkersAndOnlyOnce() =
        runTest {
            val workers = CountingDispatcher(StandardTestDispatcher(testScheduler))
            val findings = findings(workers)
            findings.prepare(rows)
            assertTrue(workers.dispatched > 0)
            val before = workers.dispatched
            // Equal text in new objects, as after the device's copy is read again.
            findings.prepare(rows.map { it.copy(subject = it.subject.toCharArray().concatToString()) })
            assertEquals(before, workers.dispatched)
            rows.forEach { assertSame(findings.of(it), findings.of(it)) }
        }

    @Test
    fun aRowWhoseTextOrFolderChangedIsReadAnew() =
        runTest {
            val findings = findings().apply { prepare(rows) }
            val other = code.copy(preview = "Your sign-in code is 735 184.")
            assertNotSame(findings.of(code), findings.of(other))
            assertEquals(
                "735184",
                findings
                    .of(other)
                    .code
                    ?.value
                    ?.filter { it.isDigit() },
            )
            assertNull(findings.of(parcel.copy(location = spam.location)).shipment)
            assertNotNull(findings.of(spam.copy(location = parcel.location)).shipment)
        }

    @Test
    fun accountsNeverShareWhatTheirMailTells() =
        runTest {
            val theirs = letter.copy(id = "b/code", emailId = "code", location = code.location.copy(accountId = "b"))
            val findings = findings().apply { prepare(listOf(code, theirs)) }
            assertNotNull(findings.of(code).code)
            assertNull(findings.of(theirs).code)
            val known = findings.of(code)
            findings.clear()
            assertNotSame(known, findings.of(code))
        }

    @Test
    fun aLongListKeepsAllItsRowsAndDropsOthers() =
        runTest {
            val findings = findings().apply { prepare(rows) }
            val known = findings.of(code)
            val long = List(1_200) { letter.copy(id = "a/$it", emailId = "$it") }
            findings.prepare(long)
            long.forEach { assertSame(findings.of(it), findings.of(it)) }
            assertNotSame(known, findings.of(code))
        }

    @Test
    fun aListShowsOnceItsRowsAreRead() =
        runTest {
            val workers = HeldWorkers()
            val findings = findings(workers)
            val feed = InboxFeedState(source { rows }.prepared(findings), this)
            feed.refresh()
            advanceUntilIdle()
            assertEquals(emptyList(), feed.messages)
            assertTrue(feed.loading)
            while (workers.runWaiting()) advanceUntilIdle()
            assertEquals(rows, feed.messages)
            assertFalse(feed.loading)
            feed.messages.forEach { assertSame(findings.of(it), findings.of(it)) }
        }

    @Test
    fun aLoadThatIsReplacedLeavesNothingBehind() =
        runTest {
            val workers = HeldWorkers()
            val findings = findings(workers)
            val load = launch { source { rows }.prepared(findings).messages(MailScope.Inbox) }
            runCurrent()
            load.cancel()
            while (workers.runWaiting()) runCurrent()
            assertTrue(load.isCompleted)
            assertNotSame(findings.of(code), findings.of(code))
        }

    private fun source(rows: () -> List<MailMessage>) =
        object : MailSource {
            override suspend fun messages(scope: MailScope) = InboxSnapshot(rows())

            override suspend fun cached(
                scope: MailScope,
                query: MailQuery,
            ) = InboxSnapshot(rows())
        }

    private class CountingDispatcher(
        private val threads: CoroutineDispatcher,
    ) : CoroutineDispatcher() {
        var dispatched = 0

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) {
            dispatched++
            threads.dispatch(context, block)
        }
    }

    /** Workers that do nothing until the test lets them. */
    private class HeldWorkers : CoroutineDispatcher() {
        private val waiting = ArrayDeque<Runnable>()

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) = waiting.addLast(block)

        /** Runs what waits; false when nothing did. */
        fun runWaiting(): Boolean {
            val ready = waiting.toList().onEach { waiting.removeFirst() }
            ready.forEach { it.run() }
            return ready.isNotEmpty()
        }
    }
}
