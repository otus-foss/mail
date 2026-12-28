package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.INBOX_AND_RECEIPTS
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.at
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.receivedAt
import com.otusfoss.mail.testing.source
import com.otusfoss.mail.testing.threadId
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A list of which only the first pages show never has a gap the user cannot see, online or offline. */
class PartialListTest {
    @Test
    fun aListTheServerFollowsHasNoGap() = everyStep(MailScope.Inbox, follows = true)

    @Test
    fun aListTheServerCannotFollowHasNoGap() = everyStep(MailScope.Inbox, follows = false)

    @Test
    fun severalFoldersTheServerFollowsHaveNoGap() = everyStep(MailScope.AllMail, follows = true)

    @Test
    fun severalFoldersTheServerCannotFollowHaveNoGap() = everyStep(MailScope.AllMail, follows = false)

    private fun everyStep(
        scope: MailScope,
        follows: Boolean,
    ) = runTest {
        repeat(SEEDS) { seed ->
            val device = Device(Random(seed), scope, follows)
            device.refresh()
            repeat(STEPS) { step ->
                device.step()
                device.check("follows $follows, seed $seed, step $step")
            }
            device.reconnect("follows $follows, seed $seed")
        }
    }

    /** One device, and a server whose mail also changes elsewhere. */
    private class Device(
        private val random: Random,
        private val scope: MailScope,
        private val follows: Boolean,
    ) {
        private val store = adaLogins()
        private val cache = InMemoryMailCache()
        private val server = FakeMailServer(INBOX_AND_RECEIPTS, (1..20).joinToString { mail("m$it", 5000 - it * 20) })
        private var source: JmapMailSource = started()
        private var newest = 5000
        private var shown = InboxSnapshot(emptyList())

        /** The server's list when the device last heard all of it, or null once a page came from a newer one. */
        private var known: List<String>? = emptyList()
        private var changed = false

        init {
            server.followsQueries = follows
        }

        private fun started(): JmapMailSource = server.source(store, cache, limit = 2)

        /** The newest mail of each conversation in the folders of [scope]. */
        private fun listed(): List<String> =
            (if (scope == MailScope.Inbox) listOf(INBOX) else listOf(INBOX, RECEIPTS))
                .flatMap(server::listed)
                .distinct()
                .sortedByDescending { server.email(it)?.receivedAt }
                .distinctBy { server.email(it)?.threadId }

        private fun rows() = shown.messages.map { it.emailId }

        suspend fun refresh() {
            shown = source.messages(scope, MailQuery())
            if (shown.unavailable.isNotEmpty()) return
            known = listed()
            changed = false
        }

        private suspend fun more() {
            val requests = server.bodies.size
            shown = source.more(scope, MailQuery())
            if (changed && server.bodies.size > requests) known = null
        }

        suspend fun step() {
            when (random.nextInt(13)) {
                10 -> {
                    elsewhere { anyRow()?.let(::reply) }
                }

                0, 1 -> {
                    elsewhere { server.add(mail("x${++newest}", newest)) }
                }

                2 -> {
                    elsewhere { repeat(5) { server.add(mail("x${++newest}", newest)) } }
                }

                3 -> {
                    elsewhere { anyRow()?.let(::archive) }
                }

                4 -> {
                    elsewhere {
                        anyRow()?.let { id ->
                            server.update(
                                id,
                            ) { it.at("keywords/\$seen", JsonPrimitive(true)) }
                        }
                    }
                }

                5 -> {
                    if (follows) {
                        elsewhere {
                            server.add(
                                mail(
                                    "old${++newest}",
                                    5000 - random.nextInt(1, 20) * 20 - newest % 19 - 1,
                                ),
                            )
                        }
                    }
                }

                6 -> {
                    restart()
                }

                7 -> {
                    server.down = !server.down
                }

                8 -> {
                    dropped { if (random.nextBoolean()) refresh() else more() }
                }

                9 -> {
                    refresh()
                }

                else -> {
                    more()
                }
            }
        }

        private fun anyRow() = listed().randomOrNull(random)

        /** Moves the whole conversation of the row [id], as the app does. */
        private fun archive(id: String) {
            val thread = server.email(id)?.threadId
            server.listed(INBOX).filter { server.email(it)?.threadId == thread }.forEach { mail ->
                server.update(
                    mail,
                ) { it.at("mailboxIds/$INBOX", JsonNull).at("mailboxIds/$RECEIPTS", JsonPrimitive(true)) }
            }
        }

        private fun reply(to: String) {
            val thread = server.email(to)?.threadId.orEmpty()
            val email = mail("x${++newest}", newest)
            val own = Json.parseToJsonElement(email).jsonObject.threadId
            server.add(email.replace("\"$own\"", "\"$thread\""))
        }

        private fun elsewhere(change: () -> Unit) {
            change()
            changed = true
        }

        private suspend fun restart() {
            source = started()
            shown = source.cached(scope, MailQuery())
        }

        private suspend fun dropped(load: suspend () -> Unit) {
            server.answersLeft = random.nextInt(3)
            load()
            server.answersLeft = Int.MAX_VALUE
        }

        fun check(step: String) {
            val rows = rows()
            assertEquals(rows.distinct(), rows, "Doubled at $step")
            assertEquals(rows.sortedByDescending { server.email(it)?.receivedAt }, rows, "Order at $step")
            val listed = known ?: return
            assertEquals(listed.take(rows.size), rows, "Gap at $step")
            assertTrue(shown.hasMore || rows == listed, "Looks finished at $step")
        }

        /** Back online the list is the server's again, down to its end. */
        suspend fun reconnect(run: String) {
            server.down = false
            refresh()
            check(run)
            while (shown.hasMore) more()
            assertEquals(listed(), rows(), run)
        }

        private fun mail(
            id: String,
            minute: Int,
        ): String {
            fun Int.padded() = toString().padStart(2, '0')
            val time = "2026-10-1${minute / 1440}T${(minute / 60 % 24).padded()}:${(minute % 60).padded()}:00Z"
            return emailAt(id, hour = 1).replace("2026-10-18T01:00:00Z", time)
        }
    }

    private companion object {
        const val INBOX = "a"
        const val RECEIPTS = "r"
        const val SEEDS = 30
        const val STEPS = 40
    }
}
