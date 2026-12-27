package com.otusfoss.mail.feature.subscriptions.data

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

/** Loads after the first, each compared with a scan that starts from nothing. */
class SubscriptionsRescanTest : RescanFixture() {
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
    fun aNewsletterAlsoPutInTrashIsHiddenOffline() =
        runTest {
            server.emails += (1 until 130).map { mail(it) }
            server.emails += mail(0, "both")
            load()
            server.emails[server.emails.lastIndex] =
                mail(0, "both").replace("""{"a": true}""", """{"a": true, "t": true}""")
            server.changed()
            assertTrue("both" in load().found.flatMap { row -> row.mails.map { it.message.emailId } })
            server.read.clear()
            load()
            assertEquals(emptyList(), server.read)
            server.down = true
            assertTrue("both" !in load().found.flatMap { row -> row.mails.map { it.message.emailId } })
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
    fun aReleaseFromBeforeTheKeptScanMayRunInBetween() =
        runTest {
            server.emails += (0 until 200).map { mail(it) }
            load()
            remove("m0")
            server.emails += listOf(mail(201, "new", daysAgo = 0), mail(202, "plain", daysAgo = 0))
            server.changed()
            // That release replaces the newsletters and leaves the kept scan, which it does not know.
            val older = InMemoryMailCache().also { load(it) }
            val rows = older.readAll("ada", CacheKind.Newsletter)
            cache.write("ada") {
                clear(CacheKind.Newsletter)
                rows.forEach { (id, json) -> put(CacheKind.Newsletter, id, json) }
            }
            server.read.clear()
            assertSameAsAFirstLoad()
            server.read.clear()
            load()
            assertEquals(emptyList(), server.read)
        }

    @Test
    fun randomHistoriesGiveWhatAFirstLoadGives() =
        runTest {
            repeat(60) { seed ->
                val random = Random(seed)
                val kept = InMemoryMailCache()
                server.emails.clear()
                server.ignoresHeaders = random.nextInt(4) > 0
                server.maxIds = if (random.nextBoolean()) 100 + random.nextInt(60) else Int.MAX_VALUE
                server.silently = random.nextBoolean()
                server.counts = random.nextBoolean()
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
