package com.otusfoss.mail.core.reminders.data

import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.core.reminders.domain.ReminderReason
import com.otusfoss.mail.core.reminders.domain.ReplyFinding
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.testing.FakeThreadServer
import com.otusfoss.mail.testing.RUBY
import com.otusfoss.mail.testing.ThreadLimits
import com.otusfoss.mail.testing.ThreadedMail
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Many mails looked up together get the answers that each gets alone, in as few requests as possible. */
class JmapReplyLookupAllTest {
    private var own: OwnAddresses? = ADDRESSES
    private var ownReads = 0

    private fun lookup(server: FakeThreadServer) =
        JmapReplyLookup(server.connections) {
            ownReads++
            own
        }

    private suspend fun findAll(
        server: FakeThreadServer,
        waiting: List<String>,
    ): Map<String, ReplyFinding> =
        lookup(server).findAll("ada", waiting.associate(::waits)).mapKeys { (mail, _) -> mail.emailId }

    private suspend fun findEach(
        server: FakeThreadServer,
        waiting: List<String>,
    ): Map<String, ReplyFinding> =
        waiting.associateWith { id -> waits(id).let { (mail, reason) -> lookup(server).find(mail, reason) } }

    @Test
    fun oneRequestAnswersForEveryMail() =
        runTest {
            val server =
                FakeThreadServer(
                    (1..50).map { sent("s$it") } +
                        reply("inThread", thread = "t-s1") +
                        reply("elsewhere", thread = "other", answers = listOf("s2@otus.mail")) +
                        reply("mine", thread = "t-s3", from = "ada@work.example") +
                        reply("mineToo", thread = "t-s4", from = "ada@example.org") +
                        sent("s51").copy(draft = true),
                )
            val findings = findAll(server, (1..51).map { "s$it" })
            val ends = findings.filterValues { it != ReplyFinding.NoReply }
            assertEquals(
                mapOf("s1" to ReplyFinding.Replied, "s2" to ReplyFinding.Replied, "s51" to ReplyFinding.Gone),
                ends,
            )
            assertEquals(51, findings.size)
            assertEquals(1, server.requests)
            assertEquals(1, ownReads)
        }

    @Test
    fun aMissingMailIsConfirmedBeforeItCountsAsGone() =
        runTest {
            val server = FakeThreadServer(listOf(sent("s1")))
            assertEquals(
                mapOf("s1" to ReplyFinding.NoReply, "deleted" to ReplyFinding.Gone),
                findAll(server, listOf("s1", "deleted")),
            )
            assertEquals(2, server.requests)
        }

    @Test
    fun aSearchCutShortAsksForEachMailAlone() =
        runTest {
            val loud = (1..3).map { reply("own$it", "other$it", "ada@example.org", listOf("s1@otus.mail"), day = 9) }
            val quiet = reply("r1", thread = "elsewhere", answers = listOf("s2@otus.mail"), day = 2)
            val server = FakeThreadServer(listOf(sent("s1"), sent("s2"), quiet) + loud, ThreadLimits(found = 3))
            assertEquals(
                mapOf("s1" to ReplyFinding.NoReply, "s2" to ReplyFinding.Replied),
                findAll(server, listOf("s1", "s2")),
            )
        }

    @Test
    fun threadsPastTheServersLimitArriveInParts() =
        runTest {
            val waiting = (1..5).map { "s$it" }
            val mails =
                waiting.flatMap { id -> listOf(sent(id)) + (1..3).map { reply("$id-$it", "t-$id", "ada@example.org") } }
            val server = FakeThreadServer(mails + reply("late", thread = "t-s5"), ThreadLimits(objects = 5))
            val findings = findAll(server, waiting)
            assertEquals(listOf("s5"), findings.filterValues { it == ReplyFinding.Replied }.keys.toList())
            assertEquals(3, server.requests, "The shared request, the threads, and their emails")
        }

    @Test
    fun aFailedSearchLeavesTheThreadsRepliesAndIsUnknownForTheRest() =
        runTest {
            val mails = listOf(sent("s1"), sent("s2"), reply("r1", thread = "t-s1"))
            val refusing =
                FakeThreadServer(mails) { _, method -> "serverUnavailable".takeIf { method == "Email/query" } }
            assertEquals(
                mapOf("s1" to ReplyFinding.Replied, "s2" to ReplyFinding.Unknown),
                findAll(refusing, listOf("s1", "s2")),
            )
        }

    @Test
    fun aServerThatIsAwayOrAddressesNobodyCanReadAreUnknown() =
        runTest {
            val mails = listOf(sent("s1"), sent("s2"), reply("r1", thread = "t-s1"))
            val away = FakeThreadServer(mails, dropped = { true })
            assertTrue(findAll(away, listOf("s1", "s2")).values.all { it == ReplyFinding.Unknown })
            own = null
            assertEquals(
                mapOf("s1" to ReplyFinding.Unknown, "s2" to ReplyFinding.NoReply),
                findAll(FakeThreadServer(mails), listOf("s1", "s2")),
            )
        }

    @Test
    fun randomMailGetsTheAnswersEachMailGetsAlone() =
        runTest {
            val random = Random(SEED)
            repeat(ROUNDS) { round ->
                val waiting = (0 until random.nextInt(1, 12)).map { "s$it" }
                val mails = randomMail(random, waiting)
                val limits = ThreadLimits(random.nextInt(1, 30), random.nextInt(3, 17), random.nextInt(1, 30))
                own = ADDRESSES.takeIf { round % OWN_MISSING != 0 }
                val alone = findEach(FakeThreadServer(mails, limits), waiting)
                assertEquals(alone, findAll(FakeThreadServer(mails, limits), waiting), "Round $round with $limits")
                val broken = random.nextInt(1, 6)
                val shaky = FakeThreadServer(mails, limits, dropped = { it == broken })
                val wrong = findAll(shaky, waiting).filter { (id, it) -> it != alone[id] && it != ReplyFinding.Unknown }
                assertTrue(wrong.isEmpty(), "Round $round without request $broken: $wrong instead of $alone")
            }
        }

    private fun randomMail(
        random: Random,
        waiting: List<String>,
    ): List<ThreadedMail> {
        val threads = waiting.map { "t-$it" } + listOf("t-s0", "other1", "other2")
        val messageIds = waiting.map { "$it@otus.mail" } + "1@otus.mail"
        val kept =
            waiting
                .filter { random.nextInt(8) > 0 }
                .map { sent(it).copy(thread = threads.random(random), draft = random.nextInt(12) == 0) }
        return kept +
            (0 until random.nextInt(0, 25)).map {
                ThreadedMail(
                    id = "r$it",
                    thread = threads.random(random),
                    from = listOf("ruby@example.org", "Ada@Example.org", "ada@work.example", "").random(random),
                    receivedAt = "2026-11-0${random.nextInt(1, 10)}T09:00:00Z",
                    answers = List(random.nextInt(3)) { messageIds.random(random) },
                    draft = random.nextInt(8) == 0,
                    automatic = random.nextInt(6) == 0,
                )
            }
    }

    private fun waits(id: String): Pair<MessageKey, ReminderReason.NoReply> =
        MessageKey("ada", id) to ReminderReason.NoReply("$id@otus.mail", listOf(RUBY), SENT, ReplyWait.Days(3))

    private fun sent(id: String) = ThreadedMail(id, "t-$id", receivedAt = "2026-11-05T12:00:00Z")

    private fun reply(
        id: String,
        thread: String,
        from: String = "ruby@example.org",
        answers: List<String> = emptyList(),
        day: Int = 6,
    ) = ThreadedMail(id, thread, from, "2026-11-0${day}T09:00:00Z", answers)

    private companion object {
        val ADDRESSES = OwnAddresses(mapOf("ada" to listOf("ada@example.org", "ada@work.example")))
        val SENT = Instant.parse("2026-11-05T12:00:00Z").toEpochMilliseconds()
        const val SEED = 7
        const val ROUNDS = 150
        const val OWN_MISSING = 7
    }
}
