package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.INBOX_AND_RECEIPTS
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.at
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A new process starts a list with its first page and pages the rest in from the device. */
class ListLengthTest {
    private val store = adaLogins()
    private val cache = InMemoryMailCache()
    private val server = FakeMailServer(INBOX_AND_RECEIPTS, (1..20).joinToString { mail(it) })
    private val all = (1..20).map { "m$it" }

    /** The source of a process that starts now, over the cache the last one left. */
    private fun restarted() = server.source(store, cache, limit = 2)

    private fun mail(n: Int) = mailAt("m$n", day = 10, hour = 23 - n)

    private suspend fun JmapMailSource.shown() = messages(MailScope.Inbox, MailQuery()).messages.map { it.emailId }

    private suspend fun JmapMailSource.kept() = cached(MailScope.Inbox, MailQuery()).messages.map { it.emailId }

    private suspend fun JmapMailSource.next() = more(MailScope.Inbox, MailQuery()).messages.map { it.emailId }

    private suspend fun JmapMailSource.scrolledToTheEnd(): List<String> {
        while (true) {
            val page = more(MailScope.Inbox, MailQuery())
            if (!page.hasMore) return page.messages.map { it.emailId }
        }
    }

    private suspend fun scrolledBefore(follows: Boolean) {
        server.followsQueries = follows
        val source = restarted()
        source.shown()
        assertEquals(all, source.scrolledToTheEnd())
    }

    @Test
    fun aRestartAsksForAndShowsTheFirstPage() =
        runTest {
            scrolledBefore(follows = false)
            val source = restarted()
            assertEquals(listOf("m1", "m2"), source.kept())
            assertEquals(listOf("m1", "m2"), source.shown())
            assertEquals(JsonPrimitive(2), server.calls("Email/query").last()["limit"])
        }

    @Test
    fun aRefreshInTheSameProcessKeepsThePagesFromTheDevice() =
        runTest {
            for (follows in listOf(false, true)) {
                scrolledBefore(follows)
                val source = restarted()
                source.shown()
                val scrolled = source.next()
                assertEquals(all.take(8), scrolled)
                assertEquals(scrolled, source.shown())
            }
        }

    @Test
    fun newMailPushesNoRowOffAFollowedList() =
        runTest {
            scrolledBefore(follows = true)
            val source = restarted()
            source.next()
            server.add(mailAt("new", day = 10, hour = 23))
            assertEquals(listOf("new") + all.take(8), source.shown())
        }

    @Test
    fun offlineTheDeviceShowsEveryRowItHas() =
        runTest {
            for (follows in listOf(false, true)) {
                scrolledBefore(follows)
                server.down = true
                val source = restarted()
                val first = source.messages(MailScope.Inbox, MailQuery())
                assertEquals(listOf("m1", "m2"), first.messages.map { it.emailId })
                assertTrue(first.hasMore)
                source.next()
                val end = source.more(MailScope.Inbox, MailQuery())
                assertEquals(all, end.messages.map { it.emailId })
                assertEquals(MailFailure.Unreachable, end.unavailable.single().reason, "The notice stays")
                server.down = false
            }
        }

    @Test
    fun pagesTheDeviceHoldsTakeNoRequest() =
        runTest {
            scrolledBefore(follows = true)
            val source = restarted()
            source.shown()
            val requests = server.bodies.size
            assertEquals(all, source.scrolledToTheEnd())
            assertEquals(requests, server.bodies.size)
        }

    @Test
    fun mailThatArrivedMeanwhileLeavesNoGap() =
        runTest {
            scrolledBefore(follows = false)
            val added = (1..5).map { "new$it" }
            added.asReversed().forEachIndexed { index, id -> server.add(mailAt(id, day = 11 + index, hour = 10)) }
            val source = restarted()
            assertEquals(added + all.take(2), source.shown())
            server.down = true
            assertEquals(added + all, restarted().run { repeat(5) { next() }.let { kept() } })
            server.down = false
            assertEquals(added + all, source.scrolledToTheEnd())
        }

    @Test
    fun aRowAddedFurtherDownIsThereOffline() =
        runTest {
            scrolledBefore(follows = true)
            server.add(mailAt("between", day = 10, hour = 12))
            restarted().shown()
            server.down = true
            assertEquals(server.inboxRows(), restarted().run { repeat(5) { next() }.let { kept() } })
        }

    @Test
    fun offlineTheListStopsAtMailTheDeviceLacks() =
        runTest {
            scrolledBefore(follows = true)
            cache.write(ADA_LOGIN.id) { remove(CacheKind.Email, setOf("m7")) }
            server.down = true
            val source = restarted()
            repeat(3) { source.next() }
            val end = source.more(MailScope.Inbox, MailQuery())
            assertEquals(all.take(6), end.messages.map { it.emailId })
            assertTrue(end.hasMore, "It is not the end of the list")
            server.down = false
            assertEquals(all, source.scrolledToTheEnd())
        }

    @Test
    fun aListTheServerCanFollowAgainIsAskedForWholeOnce() =
        runTest {
            scrolledBefore(follows = false)
            server.followsQueries = true
            val source = restarted()
            source.shown()
            val limits = server.calls("Email/query").takeLast(2).map { it["limit"] }
            assertEquals(listOf(JsonPrimitive(2), JsonPrimitive(all.size)), limits)
            val asked = server.calls("Email/query").size
            assertEquals(listOf("m1", "m2"), source.shown())
            assertEquals(asked, server.calls("Email/query").size)
        }

    @Test
    fun aRowTheDeviceLacksComesFromTheServer() =
        runTest {
            scrolledBefore(follows = true)
            val source = restarted()
            // It arrives between the older rows, below the first page.
            server.add(mailAt("between", day = 10, hour = 12))
            assertEquals(listOf("m1", "m2"), source.shown())
            val rows = source.scrolledToTheEnd()
            assertEquals(all.toSet() + "between", rows.toSet())
            assertEquals(server.inboxRows(), rows)
        }

    @Test
    fun aWholeListReachesTheRowsOfEarlierProcesses() =
        runTest {
            scrolledBefore(follows = false)
            val source = restarted()
            source.showWhole(MailScope.Inbox, MailQuery())
            assertEquals(all, source.kept())
            source.showWhole(MailScope.Inbox, MailQuery(), on = false)
            assertEquals(listOf("m1", "m2"), source.kept())
            source.showWhole(MailScope.Inbox, MailQuery())
            assertEquals(all, source.shown())
            assertEquals(listOf("m1", "m2"), restarted().kept())
        }

    @Test
    fun severalFoldersPageInTogether() =
        runTest {
            val scope = MailScope.AllMail
            (1..20 step 2).forEach { n ->
                server.update("m$n") { it.at("mailboxIds/a", JsonNull).at("mailboxIds/r", JsonPrimitive(true)) }
            }
            val before = restarted()
            before.messages(scope, MailQuery())
            do {
                val page = before.more(scope, MailQuery())
            } while (page.hasMore)
            server.down = true
            val source = restarted()
            assertEquals(
                listOf("m1", "m2", "m3"),
                source
                    .cached(scope, MailQuery())
                    .messages
                    .map { it.emailId }
                    .sorted(),
            )
            repeat(2) { source.more(scope, MailQuery()) }
            val rows = source.cached(scope, MailQuery())
            assertEquals(all.toSet(), rows.messages.map { it.emailId }.toSet())
            assertFalse(rows.hasMore)
        }

    /** What a list shows is always the start of the server's, whatever happened to it in between. */
    @Test
    fun anyRunOfChangesAndRestartsEndsWithTheServersList() =
        runTest {
            repeat(60) { seed ->
                val random = Random(seed)
                val cache = InMemoryMailCache()
                val server = FakeMailServer(INBOX_AND_RECEIPTS, (1..20).joinToString { mail(it) })
                server.followsQueries = random.nextBoolean()
                var source = server.source(store, cache, limit = 2)
                source.shown()
                repeat(25) { step ->
                    when (random.nextInt(8)) {
                        0, 1 -> {
                            server.add(
                                mailAt(
                                    "x$step",
                                    day = 9 + random.nextInt(3),
                                    hour = random.nextInt(24),
                                    minute =
                                        step + 1,
                                ),
                            )
                        }

                        2 -> {
                            server.inboxRows().randomOrNull(random)?.let(server::destroy)
                        }

                        3 -> {
                            server.inboxRows().randomOrNull(random)?.let { id ->
                                server.update(id) {
                                    it.at("mailboxIds/a", JsonNull).at("mailboxIds/r", JsonPrimitive(true))
                                }
                            }
                        }

                        4 -> {
                            source = server.source(store, cache, limit = 2)
                        }

                        5, 6 -> {
                            source.next()
                        }

                        7 -> {
                            server.followsQueries = random.nextBoolean()
                        }
                    }
                    val shown = source.kept().size
                    val refreshed = source.shown()
                    assertEquals(server.inboxRows().take(refreshed.size), refreshed, "seed $seed, step $step")
                    // Each step takes at most one row away.
                    assertTrue(refreshed.size >= minOf(shown - 1, server.inboxRows().size), "seed $seed, step $step")
                }
                assertEquals(server.inboxRows(), source.scrolledToTheEnd(), "seed $seed")
            }
        }

    private companion object {
        fun mailAt(
            id: String,
            day: Int,
            hour: Int,
            minute: Int = 0,
        ): String {
            val (days, hours, minutes) = listOf(day, hour, minute).map { it.toString().padStart(2, '0') }
            return emailAt(id, hour).replace("2026-10-18T$hours:00", "2026-10-${days}T$hours:$minutes")
        }

        /** The Inbox's rows as the server lists them now. */
        fun FakeMailServer.inboxRows(): List<String> = listed("a")
    }
}
