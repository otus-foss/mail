package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

/** How the pool leaves a failing or hostile relay alone, and never lets its answers escape. */
@OptIn(ExperimentalCoroutinesApi::class)
class RelayPausesTest {
    private val endpoint = testRelay
    private val store = DeviceStore(InMemoryStringMapStore(), RelayTokenStore)

    @Test
    fun waitsAsLongAsABusyRelayAsks() =
        runTest {
            val issuer = FakeIssuer().apply { answers += status(429, "Retry-After" to "3600") }
            val credentials = tokens(issuer)

            assertNull(credentials.next(endpoint))
            advanceTimeBy(59.minutes)
            assertNull(credentials.next(endpoint))
            assertEquals(1, issuer.batches)
            advanceTimeBy(2.minutes)
            assertNotNull(credentials.next(endpoint))
        }

    @Test
    fun waitsAtLeastThePauseWhateverTheRelayAsks() =
        runTest {
            val issuer = FakeIssuer().apply { answers += status(503, "Retry-After" to "1") }
            val credentials = tokens(issuer)

            assertNull(credentials.next(endpoint))
            advanceTimeBy(14.minutes)
            assertNull(credentials.next(endpoint))
            assertEquals(1, issuer.batches)
            advanceTimeBy(2.minutes)
            assertNotNull(credentials.next(endpoint))
        }

    @Test
    fun waitsAtMostADayWhateverTheRelayAsks() =
        runTest {
            val issuer = FakeIssuer().apply { answers += status(429, "Retry-After" to "8640000") }
            val credentials = tokens(issuer)

            assertNull(credentials.next(endpoint))
            advanceTimeBy(1.days + 1.minutes)
            assertNotNull(credentials.next(endpoint))
        }

    @Test
    fun triesAgainLaterWhenTheRelayDoesNotKnowTheKeyYet() =
        runTest {
            val issuer = FakeIssuer().apply { answers += status(422) }
            val credentials = tokens(issuer)

            assertNull(credentials.next(endpoint))
            advanceTimeBy(16.minutes)
            assertNotNull(credentials.next(endpoint))
            assertEquals(2, issuer.batches)
        }

    @Test
    fun doublesThePauseForEachFailureInARow() =
        runTest {
            val issuer = FakeIssuer().apply { unreachable = true }
            val credentials = tokens(issuer)

            assertNull(credentials.next(endpoint))
            advanceTimeBy(16.minutes)
            assertNull(credentials.next(endpoint))
            assertEquals(2, issuer.requests.size)
            advanceTimeBy(16.minutes)
            assertNull(credentials.next(endpoint))
            assertEquals(2, issuer.requests.size)
            advanceTimeBy(15.minutes)
            issuer.unreachable = false
            assertNotNull(credentials.next(endpoint))
        }

    @Test
    fun discardsTheBatchWhenOneSignatureDoesNotVerify() =
        runTest {
            val issuer = FakeIssuer().apply { corruptOneSignature = true }
            val credentials = tokens(issuer)

            assertNull(credentials.next(endpoint))
            assertNull(credentials.next(endpoint))
            assertEquals(0, store.tokenCount())
            assertEquals(1, issuer.batches)
        }

    @Test
    fun keepsNoTokenOfABatchOfGarbage() =
        runTest {
            val issuer = FakeIssuer().apply { answers += ok(Random(2).nextBytes(5 * 256)) }

            assertNull(tokens(issuer).next(endpoint))
            assertEquals(0, store.tokenCount())
        }

    @Test
    fun asksForNoMoreThanTheBatchLimit() =
        runTest {
            val issuer =
                FakeIssuer().apply {
                    directoryJson =
                        directoryJson(
                            listOf(IssuerKey.vector.spki),
                            batchMax = 2,
                        )
                }

            assertNotNull(tokens(issuer).next(endpoint))
            assertEquals(
                2 + 2 * 259,
                issuer.requests
                    .last { it.path == "/v1/token-batch" }
                    .body.size,
            )
        }

    @Test
    fun refusesABatchLimitOfZero() =
        runTest {
            val issuer =
                FakeIssuer().apply {
                    directoryJson =
                        directoryJson(
                            listOf(IssuerKey.vector.spki),
                            batchMax = 0,
                        )
                }

            assertNull(tokens(issuer).next(endpoint))
            assertEquals(0, issuer.batches)
        }

    @Test
    fun pausesOnAnyOtherFailure() =
        runTest {
            val issuer = FakeIssuer().apply { failure = IllegalStateException("A broken transport") }
            val credentials = tokens(issuer)

            assertNull(credentials.next(endpoint))
            assertNull(credentials.next(endpoint))
            assertEquals(1, issuer.requests.size)
        }

    @Test
    fun givesNothingWhileTheRelayIsUnreachable() =
        runTest {
            val issuer = FakeIssuer().apply { unreachable = true }

            assertNull(tokens(issuer).next(endpoint))
            assertEquals(emptySet(), store.read().keys)
        }

    private fun TestScope.tokens(issuer: FakeIssuer): PrivacyPassTokens = testTokens(issuer, store)
}
