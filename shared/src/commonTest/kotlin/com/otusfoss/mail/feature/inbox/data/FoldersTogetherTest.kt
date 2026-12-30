package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.lastReceived
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.at
import com.otusfoss.mail.testing.boxes
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.mailSource
import com.otusfoss.mail.testing.receivedAt
import com.otusfoss.mail.testing.threadId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Two accounts read an Inbox with their own folders and each folder alone, in random order, while mail
 * arrives, often at the same time, and moves elsewhere. The lists match the server's whenever it
 * answered, and those of a new device. No list ever doubles a row or shows one of another folder.
 */
class FoldersTogetherTest {
    @Test
    fun listsMatchAServerThatTellsChanges() = everyStep(follows = true)

    @Test
    fun listsMatchAServerThatDoesNot() = everyStep(follows = false)

    private fun everyStep(follows: Boolean) =
        runTest {
            repeat(SEEDS) { seed ->
                val device = Device(Random(seed), follows)
                repeat(STEPS) { step -> device.step("follows $follows, seed $seed, step $step") }
                device.readToTheEnd("follows $follows, seed $seed")
            }
        }

    private class Device(
        private val random: Random,
        follows: Boolean,
    ) {
        private val server = FakeMailServer(BOXES)

        // The accounts load at the same time, and the fake server answers one request at a time.
        private val connections =
            adaConnections(
                store = adaLogins(ADA_LOGIN.copy(id = OTHER)),
                dispatcher = Dispatchers.Default.limitedParallelism(1),
                api = server::answer,
            )
        private val cache = InMemoryMailCache()
        private val source = started(cache)
        private val sent = mutableListOf<String>()

        init {
            server.followsQueries = follows
            repeat(20) { receive() }
        }

        /** The app started on a device that keeps [cache]. */
        private fun started(cache: MailCache) =
            mailSource(connections, cache, limit = 3, zone = { TimeZone.UTC }, ownFolders = { true })

        private fun receive(thread: String? = null) {
            val id = "m${sent.size}"
            // Four mails share each arrival time on average.
            val json = emailAt(id, hour = (sent.size + random.nextInt(4)) / 4, box = FOLDERS.random(random))
            server.add(if (thread == null) json else json.replace("\"t-$id\"", "\"$thread\""))
            sent += id
        }

        /** The rows the server lists for [folders]: the newest mail of each conversation in them. */
        private fun listed(folders: Set<String>) =
            sent
                .mapNotNull(server::email)
                .filter { mail -> mail.boxes.any { it in folders } }
                .sortedBy { it.receivedAt }
                .reversed()
                .distinctBy { it.threadId }
                .map { it.getValue("id").toString().trim('"') }

        suspend fun step(name: String) {
            val folders = CHOICES.random(random)
            when (random.nextInt(8)) {
                0, 1 -> {
                    receive()
                }

                2 -> {
                    receive(sent.random(random).let { server.email(it)?.threadId })
                }

                3 -> {
                    val (from, to) = FOLDERS.shuffled(random)
                    server.update(sent.random(random)) { mail ->
                        if (from !in mail.boxes) return@update mail
                        mail.at("mailboxIds/$from", JsonNull).at("mailboxIds/$to", JsonPrimitive(true))
                    }
                }

                4 -> {
                    check(name, folders, source.cached(scope(folders), MailQuery()))
                }

                5 -> {
                    check(name, folders, source.more(scope(folders), MailQuery()))
                }

                else -> {
                    refresh(name, folders)
                }
            }
        }

        private suspend fun refresh(
            name: String,
            folders: Set<String>,
        ) = source.messages(scope(folders), MailQuery()).also { shown ->
            check(name, folders, shown)
            // A pill's folders are a list each, so ties and where they stop differ from one list's.
            if (folders == PILL) return@also
            val expected = listed(folders)
            shown.byAccount().forEach { rows ->
                assertSameRows(folders, expected.take(rows.size), rows, name)
                assertTrue(rows.size == expected.size || (rows.size >= 3 && shown.hasMore), "Stops early, $name")
            }
        }

        /** Mail in a folder that [folders] leave out also moves its conversation up, so only all of them keep the order. */
        private fun assertSameRows(
            folders: Set<String>,
            expected: List<String>,
            rows: List<String>,
            name: String,
        ) = if (folders.size == FOLDERS.size) {
            assertEquals(expected, rows, "$name, $folders")
        } else {
            assertEquals(expected.toSet(), rows.toSet(), "$name, $folders")
        }

        private fun check(
            name: String,
            folders: Set<String>,
            shown: InboxSnapshot,
        ) {
            shown.byAccount().forEach { assertEquals(it.distinct(), it, "Doubled at $name, $folders") }
            shown.messages.groupBy { it.location.accountId }.values.forEach { rows ->
                val times = rows.map { it.lastReceived.run { "$date $time" } }
                assertEquals(times.sortedDescending(), times, "Out of order at $name, $folders")
            }
        }

        suspend fun readToTheEnd(name: String) =
            CHOICES.forEach { folders ->
                var shown = refresh(name, folders)
                while (shown.hasMore) shown = source.more(scope(folders), MailQuery())
                if (folders != PILL) shown.byAccount().forEach { assertSameRows(folders, listed(folders), it, name) }
                QUERIES.forEach { query -> assertLikeANewDevice(folders, query, "$name, $folders, $query") }
                val kept = source.cached(scope(folders), MailQuery())
                assertEquals(shown.messages.map { it.id }, kept.messages.map { it.id }, "Kept, $name, $folders")
            }

        /** The first page after a restart, and every page after it, are those of a device that kept nothing. */
        private suspend fun assertLikeANewDevice(
            folders: Set<String>,
            query: MailQuery,
            name: String,
        ) {
            val used = started(cache)
            val new = started(InMemoryMailCache())
            var shown = used.messages(scope(folders), query)
            var expected = new.messages(scope(folders), query)
            assertEquals(expected, shown, "First page, $name")
            while (expected.hasMore) expected = new.more(scope(folders), query)
            while (shown.hasMore) shown = used.more(scope(folders), query)
            assertEquals(expected, shown, "All pages, $name")
        }

        private fun InboxSnapshot.byAccount() =
            listOf(ADA_LOGIN.id, OTHER).map { id -> messages.filter { it.location.accountId == id }.map { it.emailId } }
    }

    private companion object {
        const val SEEDS = 8
        const val STEPS = 40
        const val OTHER = "bob"
        const val BOXES =
            """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "r", "name": "Receipts"},
                {"id": "w", "name": "Work"}"""
        val FOLDERS = listOf("a", "r", "w")
        val PILL = setOf("a", "r")
        val CHOICES = listOf(setOf("a", "r", "w"), setOf("r", "w"), PILL, setOf("a"), setOf("r"), setOf("w"))
        val QUERIES = listOf(MailQuery(), MailQuery(InboxFilters(quick = setOf(QuickFacet.Conversations))))

        /** The Inbox with the user's own folders, those folders without it, or the folders as a pill shows them. */
        fun scope(folders: Set<String>) =
            when (folders) {
                setOf("a", "r", "w") -> {
                    MailScope.Roles(listOf(MailboxRole.Inbox), ownFolders = true)
                }

                setOf("r", "w") -> {
                    MailScope.Roles(emptyList(), ownFolders = true)
                }

                else -> {
                    MailScope.Folders(
                        listOf(ADA_LOGIN.id, OTHER)
                            .flatMap { account -> folders.map { MailScope.Folder(account, it) } }
                            .toSet(),
                    )
                }
            }
    }
}
