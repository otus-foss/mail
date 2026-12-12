package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.relay.domain.RelayKeyProblem
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** The directory rules through the pool, after the relay refuses tokens, against a relay that signs for real. */
@OptIn(ExperimentalCoroutinesApi::class)
class RelayKeyChecksTest {
    private val endpoint = testRelay
    private val store = DeviceStore(InMemoryStringMapStore(), RelayTokenStore)

    @Test
    fun dropsARetiredKeysTokensAtOnceAndRefillsOnTheSchedule() =
        runTest {
            val issuer = FakeIssuer()
            val credentials = tokens(issuer)
            val spent = assertNotNull(credentials.next(endpoint))
            val newKey = IssuerKey.fresh()
            issuer.keys = listOf(newKey)

            credentials.rejected(endpoint, spent)
            runCurrent()

            assertEquals(2, issuer.requests.count { it.path == IssuerDirectory.PATH })
            assertEquals(0, store.tokenCount())
            assertEquals(1, issuer.batches)
            advanceTimeBy(31.minutes)
            assertEquals(
                setOf(TokenKey.of(newKey.spki)?.idText),
                store
                    .read()
                    .getValue("relay.example")
                    .tokens.keys,
            )
            assertTrue(verifiesUnder(assertNotNull(credentials.next(endpoint)), "relay.example", newKey))
        }

    @Test
    fun readsTheDirectoryAgainAtMostOnceAPause() =
        runTest {
            val issuer = FakeIssuer()
            val credentials = tokens(issuer)
            val spent = assertNotNull(credentials.next(endpoint))

            credentials.rejected(endpoint, spent)
            advanceTimeBy(10.minutes)
            credentials.rejected(endpoint, spent)
            runCurrent()
            assertEquals(2, directoryReads(issuer))

            // Counted from the last read, not from the refusal that did not read.
            advanceTimeBy(6.minutes)
            credentials.rejected(endpoint, spent)
            runCurrent()
            assertEquals(3, directoryReads(issuer))
        }

    @Test
    fun pausesARelayThatKeepsRefusingInsteadOfFetchingMore() =
        runTest {
            val issuer = FakeIssuer()
            val credentials = tokens(issuer)
            val spent = List(4) { assertNotNull(credentials.next(endpoint)) }

            spent.take(3).forEach { credentials.rejected(endpoint, it) }
            runCurrent()
            assertNotNull(credentials.next(endpoint))

            assertNull(credentials.next(endpoint))
            assertEquals(1, issuer.batches)
        }

    @Test
    fun stopsUsingARelayThatListsTooManyKeys() =
        runTest {
            val issuer = FakeIssuer()
            val credentials = tokens(issuer)
            assertNotNull(credentials.next(endpoint))
            issuer.keys = listOf(IssuerKey.vector) + List(3) { IssuerKey.fresh() }

            credentials.rejected(endpoint, "")
            runCurrent()

            assertEquals(mapOf("relay.example" to RelayKeyProblem.TooManyKeys), credentials.keyProblems.value)
            assertNull(credentials.next(endpoint))
        }

    @Test
    fun showsProblemsEarlierRunsSaved() =
        runTest {
            store.write(
                mapOf(
                    "relay.example" to
                        RelayTokenRecord(
                            hasMirror = true,
                            mirrorProblem = RelayKeyProblem.KeyNotInMirror,
                        ),
                ),
            )

            val credentials = tokens(FakeIssuer())
            runCurrent()

            assertEquals(mapOf("relay.example" to RelayKeyProblem.KeyNotInMirror), credentials.keyProblems.value)
        }

    private fun directoryReads(issuer: FakeIssuer): Int = issuer.requests.count { it.path == IssuerDirectory.PATH }

    private fun TestScope.tokens(issuer: FakeIssuer): PrivacyPassTokens = testTokens(issuer, store)
}
