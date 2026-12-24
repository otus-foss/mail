package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.CALENDAR_SESSION
import io.ktor.http.Url
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds

/** Reading ahead that waits for the server to read calendar files, when that fails or hangs. */
class DatesAheadFilesTest {
    private val harness = AheadHarness(BOB)
    private val server = harness.server.apply { session = CALENDAR_SESSION }
    private val ada = Url(ADA_LOGIN.sessionUrl).host
    private var host = ""
    private var stalled = CompletableDeferred<Unit>()

    private suspend fun stall(): Nothing {
        stalled.complete(Unit)
        awaitCancellation()
    }

    @Test
    fun aLoginWhoseFilesNeverAnswerAndABusyOneTakeTurns() =
        runTest {
            (1..30).forEach { server.add(fileMail("m$it")) }
            var bodyAsks = 0
            server.reaching = { host = it }
            // Ada stops at her first file, and Bob's server answers one batch of bodies in each pass.
            server.before = { calls ->
                val adasFile = host == ada && calls.any { it.name == "CalendarEvent/parse" }
                if (adasFile || (host != ada && calls.readsBodies() && bodyAsks++ > 0)) stall()
            }
            val ahead = harness.ahead()

            repeat(6) {
                stalled = CompletableDeferred()
                bodyAsks = 0
                val pass = launch { ahead.pass() }
                stalled.await()
                pass.cancelAndJoin()
            }

            assertEquals(15, harness.read("bob").size)
        }

    @Test
    fun aServerThatFailsOnEveryFileSetsNoneAside() =
        runTest {
            val app = harness.Run()
            val mails = listOf(fileMail("m1"), fileMail("m2"))
            app.records.read(harness.cache, "ada", mails) { app.files.note("ada", it) }
            server.refusesFiles = true

            repeat(5) { app.files.retry() }
            server.refusesFiles = false
            app.files.retry()

            assertEquals(emptySet(), harness.waiting())
        }

    @Test
    fun aFileThatTakesTheServerDownHoldsUpNoOtherMailOrFile() =
        runTest {
            (1..8).forEach { server.add(fileMail("m$it", ago = it.days)) }
            server.status = takenDownBy { calls -> calls.any { "\"b-m3\"" in it.arguments.toString() } }
            val app = harness.Run()

            // As `DateServices.readAhead` runs them.
            repeat(10) {
                app.ahead.pass()
                app.files.retry()
            }

            assertEquals(8, harness.read().size)
            assertEquals(setOf("m3"), harness.waiting())
        }

    @Test
    fun aFileThatNeverAnswersHoldsUpNoOtherOfItsLogin() =
        runTest {
            val app = harness.Run()
            app.records.read(harness.cache, "ada", (1..8).map { fileMail("m$it") }) { app.files.note("ada", it) }
            server.before = { calls -> if (calls.any { "\"b-m1\"" in it.arguments.toString() }) stall() }

            // The first cut is in the middle of five files, the second and the third at the one alone.
            repeat(3) {
                stalled = CompletableDeferred()
                val retry = launch { app.files.retry() }
                stalled.await()
                harness.time += 11.seconds
                retry.cancelAndJoin()
            }

            assertEquals(setOf("m1"), harness.waiting())
        }

    @Test
    fun aRetryCutShortByOneLoginStartsWithTheOtherNextTime() =
        runTest {
            val app = harness.Run()
            listOf("ada", "bob").forEach { login ->
                app.records.read(harness.cache, login, listOf(fileMail("m1"))) { app.files.note(login, it) }
            }
            server.reaching = { if (it == ada) stall() }

            repeat(2) {
                stalled = CompletableDeferred()
                val retry = launch { app.files.retry() }
                stalled.await()
                retry.cancelAndJoin()
            }

            assertEquals(emptySet(), harness.waiting("bob"))
            assertEquals(setOf("m1"), harness.waiting("ada"))
        }
}
