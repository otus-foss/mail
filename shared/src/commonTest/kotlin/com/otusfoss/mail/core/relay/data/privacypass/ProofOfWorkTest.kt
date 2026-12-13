package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.data.crypto.sha256
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ProofOfWorkTest {
    private val challenge = Random(5).nextBytes(72)

    @Test
    fun countsLeadingZeroBits() {
        assertEquals(0, leadingZeroBits(byteArrayOf(-1)))
        assertEquals(7, leadingZeroBits(byteArrayOf(1, -1)))
        assertEquals(12, leadingZeroBits(byteArrayOf(0, 0x08, 0)))
        assertEquals(24, leadingZeroBits(ByteArray(3)))
    }

    @Test
    fun findsWorkWithTheAskedLeadingZeros() =
        runTest {
            val solution = solution(challenge, 14)

            assertEquals(8, solution.size)
            assertTrue(leadingZeroBits(sha256(challenge + solution)) >= 14)
        }

    @Test
    fun writesTheHeaderAsChallengeDotSolution() =
        runTest {
            val header = solve(PowChallenge(base64Url.encode(challenge), 10), Dispatchers.Default)
            val (sent, solution) = header.split(".").map(base64Url::decode)

            assertEquals(challenge.toList(), sent.toList())
            assertTrue(leadingZeroBits(sha256(sent + solution)) >= 10)
            assertEquals(96, header.substringBefore(".").length)
        }

    @Test
    fun refusesTooMuchWork() =
        runTest {
            assertFailsWith<IllegalArgumentException> {
                solve(
                    PowChallenge(base64Url.encode(challenge), 25),
                    Dispatchers.Default,
                )
            }
            assertFailsWith<IllegalArgumentException> { solve(PowChallenge("not base64!", 1), Dispatchers.Default) }
        }

    @Test
    fun stopsWhenCancelled() =
        runTest {
            withContext(Dispatchers.Default) {
                withTimeout(10_000) {
                    val search = launch { solution(challenge, 64) }
                    delay(50)
                    search.cancelAndJoin()
                }
            }
        }

    @Test
    fun readsTheChallengeJson() {
        val puzzle = PowChallenge.parse("""{"challenge":"abc","bits":22,"extra":1}""")

        assertEquals("abc", puzzle?.challenge)
        assertEquals(22, puzzle?.bits)
        assertEquals(null, PowChallenge.parse("[]"))
        assertEquals(true, puzzle?.asksForWork)
        assertEquals(false, PowChallenge.parse("""{"challenge":"abc","bits":0}""")?.asksForWork)
        assertEquals(false, PowChallenge.parse("""{"bits":22}""")?.asksForWork)
    }
}
