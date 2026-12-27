package com.otusfoss.mail.feature.subscriptions.data

import com.otusfoss.core.avatar.AvatarDomainResolver
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.feature.subscriptions.domain.SubscriptionLoad
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** Loads after the first, each compared with a scan that starts from nothing. */
class SubscriptionsRescanTest {
    private val server = NewsletterServer().apply { ignoresHeaders = true }
    private val cache = InMemoryMailCache()
    private var now = Instant.parse("2026-12-22T00:00:00Z")
    private val clock =
        object : Clock {
            override fun now() = now
        }
    private val domains = AvatarDomainResolver { host -> host.split('.').takeLast(2).joinToString(".") }

    private suspend fun load(cache: MailCache = this.cache): SubscriptionLoad =
        JmapSubscriptions(
            server.connections(),
            cache,
            Mailboxes(cache),
            ServerSites(domains),
            domains,
            clock,
        ) { TimeZone.UTC }.load().last()

    private suspend fun assertSameAsAFirstLoad() = assertEquals(load(InMemoryMailCache()).rows(), load().rows())

    private fun SubscriptionLoad.rows() =
        found.map { row ->
            listOf(
                row.key,
                row.name,
                row.addresses,
                row.leavable?.message?.emailId,
                row.mails.map { it.message.emailId },
            )
        }

    /** Mail [number], as many days back as its number up to a year; every third is a newsletter. */
    private fun mail(
        number: Int,
        id: String = "m$number",
        daysAgo: Int = number % 360,
        box: String = "a",
    ) = newsletterMail(
        id = id,
        day = LocalDate(2026, 12, 21).plus(-daysAgo, DateTimeUnit.DAY).toString(),
        from = "n${number % 7}@example.org",
        name = "News ${number % 7}",
        leave = "https://example.org/$number".takeIf { number % 3 == 0 },
        box = box,
    )

    private fun remove(id: String) = server.emails.removeAll { "\"id\": \"$id\"" in it }

    @Test
    fun aSecondLoadReadsNoMailAgain() =
        runTest {
            server.emails += (0 until 250).map { mail(it) }
            val first = load()
            server.requests = 0
            server.read.clear()
            assertEquals(first.rows(), load().rows())
            assertEquals(2, server.requests)
            assertEquals(emptyList(), server.read)
        }

    @Test
    fun aScanOfOnePageIsReadInAsManyRequestsAsBefore() =
        runTest {
            server.emails += (0 until 50).map { mail(it) }
            load()
            server.emails += mail(51, "new")
            server.changed()
            server.requests = 0
            load()
            assertEquals(2, server.requests)
        }

    @Test
    fun onlyNewMailIsReadAlsoWithAnOldDate() =
        runTest {
            server.emails += (0 until 130).map { mail(it) }
            load()
            server.emails += listOf(mail(33, "new", daysAgo = 0), mail(36, "late", daysAgo = 300))
            server.changed()
            server.read.clear()
            val ids = load().found.flatMap { it.mails }.map { it.message.emailId }
            assertTrue(ids.containsAll(listOf("new", "late")))
            assertEquals(setOf("new", "late"), server.read.toSet())
            assertSameAsAFirstLoad()
        }

    @Test
    fun deletedMovedAndReturnedMailIsFollowed() =
        runTest {
            server.emails += (0 until 130).map { mail(it) }
            load()
            remove("m0")
            remove("m3")
            server.emails += mail(3, box = "t")
            server.changed()
            assertSameAsAFirstLoad()
            remove("m3")
            server.emails += mail(3)
            server.changed()
            assertSameAsAFirstLoad()
        }

    @Test
    fun aNewsletterThatLeftTrashShowsOffline() =
        runTest {
            server.emails += (1 until 130).map { mail(it) }
            server.emails += mail(0, "left").replace("""{"a": true}""", """{"a": true, "t": true}""")
            load()
            server.emails[server.emails.lastIndex] = mail(0, "left")
            server.changed()
            load()
            server.down = true
            assertTrue("left" in load().found.flatMap { row -> row.mails.map { it.message.emailId } })
        }

    @Test
    fun theYearMovesOn() =
        runTest {
            server.emails += (0 until 140).map { mail(it, daysAgo = 330 + it % 33) }
            val before = load().found.sumOf { it.mails.size }
            now += 20.days
            assertSameAsAFirstLoad()
            assertTrue(load().found.sumOf { it.mails.size } < before)
        }

    @Test
    fun olderMailTakesTheRoomUnderTheCap() =
        runTest {
            server.emails += (0 until 2_100).map { mail(it, daysAgo = it / 7) }
            load()
            (0 until 50).forEach { remove("m$it") }
            server.changed()
            server.read.clear()
            load()
            assertEquals(50, server.read.size)
            assertSameAsAFirstLoad()
        }

    @Test
    fun aServerThatCutsTheIdsIsAskedForTheRest() =
        runTest {
            server.emails += (0 until 250).map { mail(it) }
            load()
            server.maxIds = 60
            assertSameAsAFirstLoad()
        }

    @Test
    fun aServerWithHeaderConditionsIsAskedForNewslettersOnly() =
        runTest {
            server.ignoresHeaders = false
            server.emails += (0 until 250).map { mail(it) }
            load()
            server.requests = 0
            assertSameAsAFirstLoad()
            server.requests = 0
            load()
            assertEquals(1, server.requests)
        }

    @Test
    fun idsThatNameOtherMailAreReadAgain() =
        runTest {
            server.emails += (0 until 160).map { mail(it) }
            load()
            // Set up again: the ids start over, and the server happens to know the old state.
            server.emails.clear()
            server.emails += (0 until 160).map { mail(it + 1, id = "m$it") }
            assertSameAsAFirstLoad()
        }

    @Test
    fun aForgottenStateReadsAllMailAgain() =
        runTest {
            server.emails += (0 until 160).map { mail(it) }
            load()
            server.states.clear()
            server.changed()
            server.read.clear()
            load()
            assertEquals(160, server.read.size)
            assertSameAsAFirstLoad()
        }

    @Test
    fun aScanCutOffInTheMiddleIsNotKept() =
        runTest {
            server.emails += (0 until 250).map { mail(it) }
            server.dropsAfter = 3
            assertEquals(setOf("ada"), load().failedAccounts)
            server.dropsAfter = null
            assertSameAsAFirstLoad()
            server.emails += (250 until 600).map { mail(it) }
            server.changed()
            server.dropsAfter = server.requests + 4
            assertEquals(setOf("ada"), load().failedAccounts)
            server.dropsAfter = null
            assertSameAsAFirstLoad()
        }

    @Test
    fun whatTheDeviceLostIsReadAgain() =
        runTest {
            server.emails += (0 until 130).map { mail(it) }
            load()
            cache.write("ada") { remove(CacheKind.Newsletter, listOf("m3")) }
            assertSameAsAFirstLoad()
            val kept = cache.value("ada", "newsletters:scan")!!
            cache.write("ada") { putValue("newsletters:scan", kept.replace("\"receivedAt\",", "")) }
            server.read.clear()
            load()
            assertEquals(130, server.read.size)
        }

    @Test
    fun aRemovedLoginLeavesNoScanBehind() =
        runTest {
            server.emails += (0 until 130).map { mail(it) }
            load()
            cache.forget("ada")
            server.read.clear()
            load()
            assertEquals(130, server.read.size)
        }

    @Test
    fun randomHistoriesGiveWhatAFirstLoadGives() =
        runTest {
            repeat(60) { seed ->
                val random = Random(seed)
                val kept = InMemoryMailCache()
                server.emails.clear()
                server.ignoresHeaders = random.nextInt(4) > 0
                var next = 0
                repeat(8) {
                    repeat(random.nextInt(90)) { server.emails += mail(next++, daysAgo = random.nextInt(380)) }
                    repeat(random.nextInt(12)) { server.emails.removeRandom(random) }
                    repeat(random.nextInt(12)) { server.emails.moveRandom(random) }
                    server.changed()
                    now += random.nextInt(4).days
                    server.dropsAfter = (server.requests + random.nextInt(4)).takeIf { random.nextInt(4) == 0 }
                    load(kept)
                    server.dropsAfter = null
                    assertEquals(load(InMemoryMailCache()).rows(), load(kept).rows(), "history $seed")
                }
            }
        }

    private fun MutableList<String>.removeRandom(random: Random) {
        if (isNotEmpty()) removeAt(random.nextInt(size))
    }

    private fun MutableList<String>.moveRandom(random: Random) {
        val index = indices.randomOrNull(random) ?: return
        val (from, to) = listOf("""{"a": true}""", """{"t": true}""").shuffled(random)
        this[index] = this[index].replace(from, to)
    }
}
