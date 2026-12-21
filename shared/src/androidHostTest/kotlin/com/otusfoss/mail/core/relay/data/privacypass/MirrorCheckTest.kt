package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.relay.data.RelayUnreachable
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.RelayKeyProblem
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** The key mirror check through the pool; the mirror's tunnel asks the pool for its token like any other. */
@OptIn(ExperimentalCoroutinesApi::class)
class MirrorCheckTest {
    private val endpoint = testRelay
    private val store = DeviceStore(InMemoryStringMapStore(), RelayTokenStore)
    private val vectorMirror = directoryJson(listOf(IssuerKey.vector.spki))

    @Test
    fun spendsOneTokenOnTheMirrorThenConfirmsTheKey() =
        runTest {
            lateinit var credentials: PrivacyPassTokens
            val mirrorTunnels = mutableListOf<String?>()
            credentials =
                tokens(FakeIssuer()) {
                    mirrorTunnels += credentials.next(it)
                    directoryJson(listOf(IssuerKey.vector.spki, IssuerKey.fresh().spki), listOf(null, 2_000_000_000))
                }

            val header = assertNotNull(credentials.next(endpoint))

            assertTrue(verifiesUnder(assertNotNull(mirrorTunnels.single()), "relay.example", IssuerKey.vector))
            assertTrue(verifiesUnder(header, "relay.example", IssuerKey.vector))
            assertTrue(credentials.keyProblems.value.isEmpty())
        }

    @Test
    fun givesOtherTunnelsNoUncheckedTokenWhileTheMirrorRuns() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            lateinit var credentials: PrivacyPassTokens
            var mirrorToken: String? = null
            credentials =
                tokens(FakeIssuer()) {
                    gate.await()
                    mirrorToken = credentials.next(it)
                    vectorMirror
                }

            val first = async { credentials.next(endpoint) }
            runCurrent()
            val concurrent = credentials.next(endpoint)
            gate.complete(Unit)

            assertNull(concurrent)
            assertNotNull(first.await())
            assertNotNull(mirrorToken)
            assertEquals(3, store.tokenCount())
        }

    @Test
    fun refillsOtherRelaysWhileOneChecksItsMirror() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            val other = endpoint.copy(host = "other.example")
            val credentials =
                tokens(FakeIssuer()) {
                    if (it.host == "relay.example") gate.await()
                    null
                }

            val waiting = async { credentials.next(endpoint) }
            runCurrent()

            assertNotNull(credentials.next(other))
            gate.complete(Unit)
            assertNotNull(waiting.await())
        }

    @Test
    fun stopsUsingARelayWhoseKeyTheMirrorLacks() =
        runTest {
            val issuer = FakeIssuer()
            val credentials = tokens(issuer) { directoryJson(listOf(IssuerKey.fresh().spki)) }

            assertNull(credentials.next(endpoint))

            assertEquals(mapOf("relay.example" to RelayKeyProblem.KeyNotInMirror), credentials.keyProblems.value)
            assertEquals(0, store.tokenCount())
            advanceTimeBy(12.hours)
            assertNull(credentials.next(endpoint))
            assertEquals(1, issuer.batches)
        }

    @Test
    fun keepsTokensOfAnUncheckedKeyUntilTheMirrorAnswers() =
        runTest {
            val issuer = FakeIssuer()
            var mirrorUp = false
            val credentials =
                tokens(issuer) {
                    if (!mirrorUp) throw RelayUnreachable("The mirror is down")
                    vectorMirror
                }

            assertNull(credentials.next(endpoint))
            assertEquals(5, store.tokenCount())
            assertEquals(mapOf("relay.example" to RelayKeyProblem.MirrorUnreachable), credentials.keyProblems.value)
            mirrorUp = true
            advanceTimeBy(16.minutes)

            assertNotNull(credentials.next(endpoint))
            assertEquals(1, issuer.batches)
        }

    @Test
    fun checksTheMirrorAgainADayLaterAndRefillsAfterward() =
        runTest {
            val issuer = FakeIssuer()
            var listed = """{"token-keys":[]}"""
            lateinit var credentials: PrivacyPassTokens
            credentials =
                tokens(issuer) {
                    assertNotNull(credentials.next(it))
                    listed
                }

            assertNull(credentials.next(endpoint))
            listed = vectorMirror
            advanceTimeBy(1.days + 1.minutes)
            credentials.refillIfLow(endpoint)

            assertFalse("relay.example" in credentials.keyProblems.value)
            assertEquals(3, issuer.batches)
            assertEquals(5, store.tokenCount())
            assertNotNull(credentials.next(endpoint))
        }

    private fun TestScope.tokens(
        issuer: FakeIssuer,
        mirror: suspend (RelayEndpoint) -> String?,
    ): PrivacyPassTokens = testTokens(issuer, store, mirror)
}
