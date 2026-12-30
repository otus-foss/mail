package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.relay.data.ConnectTarget
import com.otusfoss.mail.core.relay.data.RelayConnector
import com.otusfoss.mail.core.relay.data.RelayCredentialsByAuth
import com.otusfoss.mail.core.relay.data.ScriptedConnector
import com.otusfoss.mail.core.relay.data.TunnelAttempt
import com.otusfoss.mail.core.relay.data.TunnelOpener
import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class PrivacyPassTokensTest {
    private val endpoint = testRelay
    private val store = DeviceStore(InMemoryStringMapStore(), RelayTokenStore)

    @Test
    fun fetchesVerifiableTokensWhenThePoolIsEmpty() =
        runTest {
            val issuer = FakeIssuer()

            val header = assertNotNull(tokens(issuer).next(endpoint))

            assertTrue(verifiesUnder(header, "relay.example", IssuerKey.vector))
            assertEquals(
                listOf(IssuerDirectory.PATH, PowChallenge.PATH, "/v1/token-batch"),
                issuer.requests.map { it.path },
            )
            val batch = issuer.requests.last()
            assertEquals(2 + 5 * 259, batch.body.size)
            assertEquals("application/x-otus-private-token-batch-request", batch.headers.toMap()["Content-Type"])
            assertEquals(4, store.tokenCount())
        }

    @Test
    fun refillsBeforeConnectingButTakesTheTokenOnlyAfterConnecting() =
        runTest {
            val issuer = FakeIssuer()
            val credentials = RelayCredentialsByAuth(tokens(issuer))
            val relay = ScriptedConnector("HTTP/1.1 200 OK\r\n\r\n")
            val connector =
                RelayConnector {
                    assertEquals(testPolicy.batchSize, store.tokenCount())
                    relay.connect(it)
                }
            val opener = TunnelOpener(connector, credentials, answerTimeoutMillis = 1_000, openTimeoutMillis = 30_000)

            val attempt = opener.open(endpoint, ConnectTarget("images.example", 443))

            assertIs<TunnelAttempt.Opened>(attempt).connection.close()
            assertEquals(testPolicy.batchSize - 1, store.tokenCount())
            assertEquals(1, issuer.batches)
        }

    @Test
    fun neverHandsOutATokenTwice() =
        runTest {
            val issuer = FakeIssuer()
            val first = tokens(issuer)
            val handedOut = List(12) { assertNotNull(first.next(endpoint)) }
            val reopened = List(12) { assertNotNull(tokens(issuer).next(endpoint)) }

            assertEquals(24, (handedOut + reopened).toSet().size)
            assertTrue(handedOut.all { verifiesUnder(it, "relay.example", IssuerKey.vector) })
        }

    @Test
    fun schedulesOneRefillAtARandomTimeBelowTheThreshold() =
        runTest {
            val issuer = FakeIssuer()
            val credentials = tokens(issuer)
            repeat(4) { credentials.next(endpoint) }
            runCurrent()

            assertEquals(1, issuer.batches)
            advanceTimeBy(2.minutes - 1.seconds)
            assertEquals(1, issuer.batches)
            advanceTimeBy(28.minutes + 2.seconds)
            assertEquals(2, issuer.batches)
            assertEquals(6, store.read().getValue("relay.example").tokenCount)
        }

    @Test
    fun refillsForABackgroundWorkerOnlyWhenLow() =
        runTest {
            val issuer = FakeIssuer()
            val credentials = tokens(issuer)

            credentials.refillIfLow(endpoint)
            credentials.refillIfLow(endpoint)

            assertEquals(1, issuer.batches)
        }

    @Test
    fun solvesAFreshChallengeOnceWhenTheRelayRefusesTheWork() =
        runTest {
            val issuer = FakeIssuer().apply { answers += status(403) }

            assertNotNull(tokens(issuer).next(endpoint))
            assertEquals(2, issuer.works)
        }

    @Test
    fun pausesAfterRefusedWorkTwice() =
        runTest {
            val issuer = FakeIssuer().apply { answers += listOf(status(403), status(403)) }
            val credentials = tokens(issuer)

            assertNull(credentials.next(endpoint))
            assertNull(credentials.next(endpoint))
            assertEquals(2, issuer.batches)
        }

    @Test
    fun handsEachAuthItsCredential() =
        runTest {
            val credentials = RelayCredentialsByAuth(tokens(FakeIssuer()))

            assertEquals("Bearer s3cret", credentials.next(endpoint.copy(auth = RelayAuth.Static("s3cret"))))
            assertNull(credentials.next(endpoint.copy(auth = RelayAuth.None)))
            assertTrue(assertNotNull(credentials.next(endpoint)).startsWith("PrivateToken token=\""))
        }

    @Test
    fun namesTheRelayByItsCanonicalHost() =
        runTest {
            val credentials = tokens(FakeIssuer())

            val header = assertNotNull(credentials.next(endpoint.copy(host = "Relay.Example.")))

            assertTrue(verifiesUnder(header, "relay.example", IssuerKey.vector))
            assertEquals(setOf("relay.example"), store.read().keys)
        }

    @Test
    fun sendsNoWorkWhenTheRelayAsksForNone() =
        runTest {
            val issuer = FakeIssuer(powBits = 0)

            assertNotNull(tokens(issuer).next(endpoint))
            assertTrue(
                issuer.requests
                    .last()
                    .headers
                    .none { it.first == PowChallenge.HEADER },
            )
        }

    @Test
    fun keepsPoolsOfRelaysApart() =
        runTest {
            val issuer = FakeIssuer()
            val credentials = tokens(issuer)

            credentials.next(endpoint)
            credentials.next(endpoint.copy(port = 8443))

            assertEquals(setOf("relay.example", "relay.example:8443"), store.read().keys)
        }

    private fun TestScope.tokens(issuer: FakeIssuer): PrivacyPassTokens = testTokens(issuer, store)
}
