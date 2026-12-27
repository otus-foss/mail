package com.otusfoss.mail.feature.compose.data

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.SUBMISSION_SESSION
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.composeMail
import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Holding mail for later needs `maxDelayedSend` and the FUTURERELEASE submission extension. */
class DelayedSendTest {
    private suspend fun delay(submission: String): Long? {
        val session =
            SUBMISSION_SESSION.replace(
                "\"urn:ietf:params:jmap:submission\": {}}}}",
                "\"urn:ietf:params:jmap:submission\": $submission}}}",
            )
        check(session != SUBMISSION_SESSION)
        return composeMail(adaConnections(session)).sender.maxDelaySeconds(ADA_LOGIN.id)
    }

    @Test
    fun aServerThatOffersFutureReleaseHoldsMailForItsMaximumDelay() =
        runTest {
            val held = """{"maxDelayedSend": 2592000, "submissionExtensions": {"FUTURERELEASE": [], "SIZE": []}}"""
            assertEquals(2_592_000, delay(held))
        }

    @Test
    fun withoutFutureReleaseNothingIsHeldWhateverTheDelaySays() =
        runTest {
            assertEquals(0, delay("""{"maxDelayedSend": 2592000, "submissionExtensions": {"SIZE": []}}"""))
            assertEquals(0, delay("""{"maxDelayedSend": 2592000}"""))
        }

    @Test
    fun aServerThatCannotBeReachedGivesNoLimit() =
        runTest {
            val offline = MockEngine { throw IOException("The network is down") }
            val connections = JmapConnections(JmapClient(offline), adaLogins())
            assertNull(composeMail(connections).sender.maxDelaySeconds(ADA_LOGIN.id))
        }
}
