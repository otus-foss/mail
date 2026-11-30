package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.relay.data.RelayUnreachable
import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.RelayKeyProblem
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** The key consistency rules, through the pool, against a relay that signs for real. */
@OptIn(ExperimentalCoroutinesApi::class)
class RelayKeyChecksTest {
    private val endpoint = RelayEndpoint("relay.example", auth = RelayAuth.PrivacyPass)
    private val policy = TokenPolicy(refillBelow = 3, batchSize = 5)
    private val store = DeviceStore(InMemoryStringMapStore(), RelayTokenStore)

    @Test
    fun dropsTheTokensOfARetiredKeyAfterARefusal() =
        runTest {
            val issuer = FakeIssuer()
            val credentials = tokens(issuer)
            val spent = assertNotNull(credentials.next(endpoint))
            val newKey = IssuerKey.fresh()
            issuer.keys = listOf(newKey)

            credentials.rejected(endpoint, spent)
            runCurrent()

            val record = store.read().getValue("relay.example")
            assertEquals(setOf(TokenKey.of(newKey.spki)?.idText), record.tokens.keys)
            assertTrue(verifiesUnder(assertNotNull(credentials.next(endpoint)), "relay.example", newKey))
        }

    @Test
    fun readsTheDirectoryAgainAtMostOnceAPauseAfterRefusals() =
        runTest {
            val issuer = FakeIssuer()
            val credentials = tokens(issuer)
            val spent = assertNotNull(credentials.next(endpoint))

            repeat(3) { credentials.rejected(endpoint, spent) }
            runCurrent()

            assertEquals(2, issuer.requests.count { it.path == IssuerDirectory.PATH })
        }

    @Test
    fun stopsUsingARelayThatListsTooManyKeys() =
        runTest {
            val issuer = FakeIssuer()
            val credentials = tokens(issuer)
            assertNotNull(credentials.next(endpoint))
            issuer.keys = listOf(IssuerKey.vector) + List(3) { IssuerKey.fresh() }
            advanceTimeBy(16.minutes)

            credentials.rejected(endpoint, "")
            runCurrent()

            assertEquals(mapOf("relay.example" to RelayKeyProblem.TooManyKeys), credentials.keyProblems.value)
            assertNull(credentials.next(endpoint))
        }

    @Test
    fun spendsOneTokenOnTheMirrorThenConfirmsTheKey() =
        runTest {
            val issuer = FakeIssuer()
            lateinit var credentials: PrivacyPassTokens
            val mirrorTunnels = mutableListOf<String?>()
            credentials =
                tokens(issuer) {
                    mirrorTunnels += credentials.next(it)
                    setOf(base64Url.encode(IssuerKey.vector.spki), base64Url.encode(IssuerKey.fresh().spki))
                }

            val header = assertNotNull(credentials.next(endpoint))

            assertTrue(verifiesUnder(assertNotNull(mirrorTunnels.single()), "relay.example", IssuerKey.vector))
            assertTrue(verifiesUnder(header, "relay.example", IssuerKey.vector))
            assertTrue(credentials.keyProblems.value.isEmpty())
        }

    @Test
    fun stopsUsingARelayWhoseKeyTheMirrorLacks() =
        runTest {
            val issuer = FakeIssuer()
            val credentials = tokens(issuer) { setOf(base64Url.encode(IssuerKey.fresh().spki)) }

            assertNull(credentials.next(endpoint))

            assertEquals(mapOf("relay.example" to RelayKeyProblem.KeyNotInMirror), credentials.keyProblems.value)
            assertTrue(
                store
                    .read()
                    .getValue("relay.example")
                    .tokens
                    .isEmpty(),
            )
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
                    setOf(base64Url.encode(IssuerKey.vector.spki))
                }

            assertNull(credentials.next(endpoint))
            assertEquals(5, store.read().getValue("relay.example").tokenCount)
            mirrorUp = true
            advanceTimeBy(16.minutes)

            assertNotNull(credentials.next(endpoint))
            assertEquals(1, issuer.batches)
        }

    @Test
    fun checksTheMirrorAgainADayLater() =
        runTest {
            val issuer = FakeIssuer()
            var listed = setOf<String>()
            val credentials = tokens(issuer) { listed }

            assertNull(credentials.next(endpoint))
            listed = setOf(base64Url.encode(IssuerKey.vector.spki))
            advanceTimeBy(1.days + 1.minutes)
            credentials.refillIfLow(endpoint)

            assertFalse("relay.example" in credentials.keyProblems.value)
            assertNotNull(credentials.next(endpoint))
        }

    private fun TestScope.tokens(
        issuer: FakeIssuer,
        mirror: suspend (RelayEndpoint) -> Set<String>? = { null },
    ): PrivacyPassTokens =
        PrivacyPassTokens(
            issuer,
            store,
            backgroundScope,
            mirror,
            clock = testClock(),
            random = Random(1),
            policy = policy,
            dispatcher = StandardTestDispatcher(testScheduler),
        )
}
