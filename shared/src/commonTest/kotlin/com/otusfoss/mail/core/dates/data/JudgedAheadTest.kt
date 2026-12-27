package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.DateJudge
import com.otusfoss.mail.core.dates.domain.Judgement
import com.otusfoss.mail.core.dates.domain.WordJudge
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days

/** Mail read ahead with a judge, one that comes later, and one that takes another's place. */
class JudgedAheadTest {
    private val harness = AheadHarness()
    private val server = harness.server

    private fun party(id: String) = aheadMail(id, text = "Come to our party 29 January 2027", subject = "Hello")

    private suspend fun judges() = harness.stored.records().mapValues { it.value.judge }

    @Test
    fun mailReadAheadIsJudgedAtOnce() =
        runTest {
            harness.judge = WordJudge()
            server.add(party("m1"))
            server.add(aheadMail("bill"))

            harness.ahead().pass()

            assertEquals(mapOf("m1" to 1, "bill" to null), judges())
            assertEquals(
                1,
                harness.stored
                    .records()
                    .getValue("m1")
                    .found.dates.size,
            )
        }

    @Test
    fun aJudgeThatComesLaterGetsOnlyTheMailLeftOpen() =
        runTest {
            server.add(party("m1"))
            server.add(aheadMail("bill"))
            harness.ahead().pass()
            assertEquals(mapOf("m1" to 0, "bill" to null), judges())
            val before = server.bodyAsks().size

            harness.judge = WordJudge()
            harness.ahead().pass()

            assertEquals(mapOf("m1" to 1, "bill" to null), judges())
            assertEquals(listOf("m1"), server.bodyAsks().drop(before))
        }

    @Test
    fun aJudgeThatGoesAwayAsksForNothingAgain() =
        runTest {
            harness.judge = WordJudge()
            server.add(party("m1"))
            harness.ahead().pass()
            val before = server.bodyAsks().size

            harness.judge = null
            harness.ahead().pass()
            harness.judge = WordJudge()
            harness.ahead().pass()

            assertEquals(before, server.bodyAsks().size)
            assertEquals(mapOf("m1" to 1), judges())
        }

    @Test
    fun aMailWhoseRecordCouldNotBeSavedStaysQueued() =
        runTest {
            var locked = false
            harness.judge =
                object : DateJudge by WordJudge() {
                    override fun judge(text: String): List<Judgement?> {
                        if ("second" in text && !locked) {
                            locked = true
                            harness.stored.nextWriteFails = true
                        }
                        return WordJudge().judge(text)
                    }
                }
            server.add(party("m1"))
            server.add(aheadMail("m2", ago = 2.days, text = "Come to our second party 29 January 2027"))

            harness.ahead().pass()
            assertEquals(setOf("m1"), harness.read())
            harness.ahead().pass()

            assertEquals(setOf("m1", "m2"), harness.read())
        }
}
