package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.ChangesResult
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeChangeLog
import com.otusfoss.mail.testing.adaConnections
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** `Email/changes` is read in large pages, with a limit that counts changes. */
class EmailChangePagesTest {
    @Test
    fun thousandsOfChangesTakeOneRequest() =
        runTest {
            val log = FakeChangeLog(size = 5_000)
            assertEquals((1..5_000).map { "m$it" }, log.read()?.flatMap { it.created })
            assertEquals(listOf(5_000), log.asked)
        }

    @Test
    fun theLimitCountsChangesWhateverThePageOfTheServer() =
        runTest {
            listOf(100, 500, 4_999, 5_000).forEach { cap ->
                assertEquals("s10000", FakeChangeLog(size = 10_000, cap).read()?.last()?.newState, "pages of $cap")
                assertNull(FakeChangeLog(size = 10_001, cap).read(), "pages of $cap")
            }
        }

    @Test
    fun aServerThatRefusesLargePagesIsAskedForSmallOnes() =
        runTest {
            listOf("invalidArguments", "requestTooLarge").forEach { refusal ->
                val log = FakeChangeLog(size = 250, refusesOver = 100, refusal = refusal)
                assertEquals("s250", log.read()?.last()?.newState)
                assertEquals(listOf(5_000, 100, 100, 100), log.asked)
            }
        }

    @Test
    fun aRefusalOfASmallPageEndsTheReading() =
        runTest {
            val log = FakeChangeLog(size = 250, refusesOver = 0)
            assertFailsWith<JmapException.MethodError> { log.read() }
            assertEquals(listOf(5_000, 100), log.asked)
        }

    @Test
    fun aStateForgottenBetweenPagesGivesNothing() =
        runTest {
            val log = FakeChangeLog(size = 700, cap = 500)
            val pages =
                read { body ->
                    if (log.asked.isEmpty()) log.answer(body) else FORGOTTEN
                }
            assertNull(pages)
        }

    @Test
    fun emptyPagesAreFollowedAndEndAtTheLimit() =
        runTest {
            var requests = 0
            val pages =
                read {
                    requests++
                    page(more = requests < 3)
                }
            assertEquals(3, pages?.size)
            requests = 0
            assertNull(
                read {
                    requests++
                    page(more = true)
                },
            )
            assertEquals(100, requests)
        }

    private suspend fun FakeChangeLog.read() = read(::answer)

    private suspend fun read(answer: (String) -> String?): List<ChangesResult>? =
        adaConnections { checkNotNull(answer(it)) }.mailAccount(ADA_LOGIN).emailChangePages("s0", limit = 10_000)

    private fun page(more: Boolean) =
        """{"methodResponses": [["Email/changes", {"oldState": "s0", "newState": "s1",
            "hasMoreChanges": $more}, "c0"]]}"""

    private companion object {
        const val FORGOTTEN = """{"methodResponses": [["error", {"type": "cannotCalculateChanges"}, "c0"]]}"""
    }
}
