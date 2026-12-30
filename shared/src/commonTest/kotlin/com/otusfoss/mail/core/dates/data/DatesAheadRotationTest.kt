package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.messages.data.EMAIL_STATE
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds

private val CLEO = BOB.copy(id = "cleo", sessionUrl = "https://far.example.org/.well-known/jmap", name = "Cleo")

/** Slow servers and passes that are cut: every login gets to lead, so every login is read in the end. */
class DatesAheadRotationTest {
    /** A harness whose logins all have [mails] to read and a list that just loaded. */
    private suspend fun loaded(
        harness: AheadHarness,
        mails: Int,
    ): Set<String> {
        val ids = (1..mails).map { "m$it" }
        ids.forEachIndexed { index, id -> harness.server.add(aheadMail(id, ago = (index + 1).days)) }
        harness.logins.logins().forEach { login ->
            harness.stored.write(login.id) { putValue(EMAIL_STATE, "e$mails") }
        }
        return ids.toSet()
    }

    /** Runs [passes] passes of [length], with every request taking [cost]. */
    private suspend fun AheadHarness.run(
        passes: Int,
        length: Duration,
        cost: Duration,
    ) {
        val ahead = ahead()
        repeat(passes) { passFor(ahead, length) { cost } }
    }

    private suspend fun everybodyIsRead(vararg others: com.otusfoss.core.jmap.login.JmapLogin) {
        for (length in listOf(12, 16, 20)) {
            for (cost in listOf(3, 5, 7)) {
                val harness = AheadHarness(*others)
                val ids = loaded(harness, mails = 30)
                val logins = harness.logins.logins().map { it.id }

                // Each login leads one pass in as many as there are logins, and 12 of those are enough.
                harness.run(12 * logins.size, length.seconds, cost.seconds)

                logins.forEach {
                    assertEquals(ids, harness.read(it), "$it with passes of $length s and requests of $cost s")
                }
            }
        }
    }

    @Test
    fun twoSlowLoginsAreBothRead() = runTest { everybodyIsRead(BOB) }

    @Test
    fun threeSlowLoginsAreAllRead() = runTest { everybodyIsRead(BOB, CLEO) }

    @Test
    fun aServerOutOfReachLeavesTheOtherLoginItsTurns() =
        runTest {
            val harness = AheadHarness(BOB)
            val ids = loaded(harness, mails = 60)
            harness.server.down += BOB_HOST

            harness.run(passes = 16, length = 12.seconds, cost = 4.seconds)

            assertEquals(ids, harness.read("ada"))
        }
}
