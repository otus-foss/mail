package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.testing.MethodCall
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days

/** Which failures are one mail's fault, and which leave every mail queued. */
class DatesAheadFailureTest {
    private val harness = AheadHarness()
    private val server = harness.server
    private val ids = (1..8).map { "m$it" }
    private val others = ids.toSet() - "m3"

    private fun addEight() = ids.forEachIndexed { index, id -> server.add(aheadMail(id, ago = (index + 1).days)) }

    private suspend fun queued(): List<String> = harness.place().let { it?.arrived.orEmpty() + it?.older.orEmpty() }

    @Test
    fun aMailTheServerAnswersWith500ForIsPassedOverAfterThreePasses() =
        runTest {
            addEight()
            server.status = { calls ->
                if (calls.readsBodies("m3")) HttpStatusCode.InternalServerError else HttpStatusCode.OK
            }
            val ahead = harness.ahead()

            ahead.pass()

            assertEquals(others, harness.read())
            assertEquals(listOf("m3"), queued())
            harness.passWithNewMail(ahead)
            assertEquals(listOf("m3"), queued())
            harness.passWithNewMail(ahead)
            assertEquals(emptyList(), queued())
        }

    @Test
    fun aMailWhoseAnswerNeverComesIsPassedOverAfterThreePasses() =
        runTest {
            addEight()
            server.before = { calls -> if (calls.readsBodies("m3")) throw IOException("Timed out") }
            val ahead = harness.ahead()

            ahead.pass()

            assertEquals(others, harness.read())
            assertEquals(listOf("m3"), queued())
            harness.passWithNewMail(ahead)
            harness.passWithNewMail(ahead)
            assertEquals(emptyList(), queued())
        }

    @Test
    fun aMailThatTakesTheServerDownHoldsUpNoOther() =
        runTest {
            addEight()
            server.status = takenDownBy { it.readsBodies("m3") }
            val ahead = harness.ahead()

            repeat(10) { ahead.pass() }

            assertEquals(others, harness.read())
            assertEquals(listOf("m3"), queued())
        }

    @Test
    fun brokenMailsThatFillARequestAreStillPassedOver() =
        runTest {
            addEight()
            val broken = ids.take(5)
            server.status = { calls ->
                if (broken.any { calls.readsBodies(it) }) HttpStatusCode.InternalServerError else HttpStatusCode.OK
            }
            val ahead = harness.ahead()

            repeat(4) { harness.passWithNewMail(ahead) }

            assertEquals(ids.drop(5).toSet(), harness.read().filterNot { it.startsWith("later") }.toSet())
            assertEquals(emptyList(), queued())
        }

    @Test
    fun aLoneNewMailWaitsWhileTheServerFailsForEveryBody() =
        runTest {
            val ahead = harness.ahead()
            ahead.pass()
            server.add(aheadMail("new", ago = 1.days))
            server.status = { calls ->
                if (calls.readsBodies()) HttpStatusCode.InternalServerError else HttpStatusCode.OK
            }

            repeat(5) { ahead.pass() }

            assertEquals(listOf("new"), queued())
            server.status = { HttpStatusCode.OK }
            ahead.pass()
            assertEquals(setOf("new"), harness.read())
        }

    @Test
    fun aMailWhoseEnvelopeFailsIsCountedOnceABodyComesInTheSamePass() =
        runTest {
            addEight()
            server.status = { calls ->
                val envelopeOfM3 = calls.any { "subject" in "${it.arguments}" && "\"m3\"" in "${it.arguments}" }
                if (envelopeOfM3) HttpStatusCode.InternalServerError else HttpStatusCode.OK
            }
            val ahead = harness.ahead()

            ahead.pass()
            harness.passWithNewMail(ahead)
            assertEquals(listOf("m3"), queued())
            harness.passWithNewMail(ahead)

            assertEquals(emptyList(), queued())
        }

    @Test
    fun aMailTheServerRefusesIsAskedAloneAndPassedOver() =
        runTest {
            for (refusal in listOf(HttpStatusCode.BadRequest, HttpStatusCode.PayloadTooLarge)) {
                val one = AheadHarness()
                ids.forEachIndexed { index, id -> one.server.add(aheadMail(id, ago = (index + 1).days)) }
                one.server.status = { calls -> if (calls.readsBodies("m3")) refusal else HttpStatusCode.OK }
                val ahead = one.ahead()

                ahead.pass()
                assertEquals(others, one.read(), "$refusal")
                repeat(2) { one.passWithNewMail(ahead) }

                assertEquals(emptyList(), one.place()?.older, "$refusal")
            }
        }

    @Test
    fun aRefusalThatIsNoOneMailsFaultIsNotAskedOneByOne() =
        runTest {
            val refusals =
                listOf(HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden, HttpStatusCode.TooManyRequests)
            for (refusal in refusals) {
                val one = AheadHarness()
                ids.forEachIndexed { index, id -> one.server.add(aheadMail(id, ago = (index + 1).days)) }
                val asked = mutableListOf<List<String>>()
                one.server.status = { calls ->
                    if (calls.readsBodies()) asked += ids.filter { calls.readsBodies(it) }
                    if (calls.readsBodies()) refusal else HttpStatusCode.OK
                }
                val ahead = one.ahead()

                repeat(4) { ahead.pass() }

                assertEquals(List(4) { ids.take(5) }, asked, "$refusal: the same five together, once a pass")
                assertEquals(ids, one.place()?.older, "$refusal")
            }
        }

    @Test
    fun newMailIsReadWhileABrokenOneWaits() =
        runTest {
            server.add(aheadMail("m3", ago = 2.days))
            server.status = { calls ->
                if (calls.readsBodies("m3")) HttpStatusCode.BadGateway else HttpStatusCode.OK
            }
            val ahead = harness.ahead()
            ahead.pass()

            server.add(aheadMail("m1"), aheadMail("m2"))
            ahead.pass()

            assertEquals(setOf("m1", "m2"), harness.read())
        }

    /** Runs many passes while [fails] gets 500, then one once the server is well again. */
    private suspend fun dropsNothingWhile(fails: (MethodCall) -> Boolean) {
        addEight()
        server.status = { calls ->
            if (calls.any(fails)) HttpStatusCode.InternalServerError else HttpStatusCode.OK
        }
        val ahead = harness.ahead()

        repeat(30) { ahead.pass() }

        assertEquals(ids.toSet(), queued().toSet())
        server.status = { HttpStatusCode.OK }
        ahead.pass()
        assertEquals(ids.toSet(), harness.read())
    }

    @Test
    fun aServerThatFailsOnEveryBodyDropsNothing() = runTest { dropsNothingWhile { listOf(it).readsBodies() } }

    @Test
    fun aServerThatFailsOnEveryEnvelopeDropsNothing() =
        runTest { dropsNothingWhile { it.name == "Email/get" && "subject" in it.arguments.toString() } }

    @Test
    fun aServerThatStopsAnsweringDropsNothing() =
        runTest {
            addEight()
            var dead = false
            server.status = { calls ->
                dead = dead || calls.readsBodies()
                if (dead) HttpStatusCode.ServiceUnavailable else HttpStatusCode.OK
            }

            val ahead = harness.ahead()

            // Counts live as long as the reader, so five passes of one could reach three failures.
            repeat(5) {
                dead = false
                ahead.pass()
            }

            assertEquals(ids, queued())
            server.status = { HttpStatusCode.OK }
            ahead.pass()
            assertEquals(ids.toSet(), harness.read())
        }

    @Test
    fun goingOfflineDropsNothing() =
        runTest {
            addEight()
            var offline = false
            server.before = { calls ->
                offline = offline || calls.readsBodies()
                if (offline) throw IOException("No network")
            }

            val ahead = harness.ahead()

            // Counts live as long as the reader, so five passes of one could reach three failures.
            repeat(5) {
                offline = false
                ahead.pass()
            }

            assertEquals(ids, queued())
            server.before = {}
            ahead.pass()
            assertEquals(ids.toSet(), harness.read())
        }
}
