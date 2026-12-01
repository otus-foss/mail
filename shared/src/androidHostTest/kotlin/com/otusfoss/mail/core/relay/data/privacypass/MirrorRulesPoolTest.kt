package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.relay.data.RelayUnreachable
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.RelayKeyProblem
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** The mirror's issuing key and its day of confirmation, through the pool against a relay that signs. */
@OptIn(ExperimentalCoroutinesApi::class)
class MirrorRulesPoolTest {
    private val endpoint = testRelay
    private val store = DeviceStore(InMemoryStringMapStore(), RelayTokenStore)
    private val past = 1_700_000_000L
    private val recent = 1_799_000_000L

    @Test
    fun issuesWithTheMirrorsKeyRatherThanTheDirectorysFirst() =
        runTest {
            val newer = IssuerKey.fresh()
            val issuer = FakeIssuer(keys = listOf(IssuerKey.vector, newer)).apply { notBefore = listOf(past, recent) }
            val credentials = tokens(issuer) { issuer.published() }

            repeat(3) { assertNotNull(credentials.next(endpoint)) }
            advanceTimeBy(31.minutes)

            val batches = issuer.requests.filter { it.path == "/v1/token-batch" }
            assertEquals(listOf(IssuerKey.vector.id.last(), newer.id.last()), batches.map { it.body[4] })
        }

    @Test
    fun stopsUsingARelayWhoseDirectoryMovedTheIssuingKey() =
        runTest {
            val issuer = FakeIssuer().apply { notBefore = listOf(past) }
            val credentials = tokens(issuer) { directoryJson(listOf(IssuerKey.vector.spki), listOf(past + 60)) }

            assertNull(credentials.next(endpoint))

            assertEquals(mapOf("relay.example" to RelayKeyProblem.IssuingKeyMismatch), credentials.keyProblems.value)
            assertEquals(0, store.tokenCount())
        }

    @Test
    fun usesConfirmedKeysForADayWhileTheMirrorIsDownThenStops() =
        runTest {
            var mirrorUp = true
            val issuer = FakeIssuer()
            val credentials =
                tokens(issuer) {
                    if (!mirrorUp) throw RelayUnreachable("The mirror is down")
                    issuer.published()
                }
            assertNotNull(credentials.next(endpoint))
            mirrorUp = false

            advanceTimeBy(23.hours)
            assertNotNull(credentials.next(endpoint))
            advanceTimeBy(2.hours)
            assertNull(credentials.next(endpoint))
            assertEquals(mapOf("relay.example" to RelayKeyProblem.MirrorUnreachable), credentials.keyProblems.value)

            mirrorUp = true
            advanceTimeBy(1.hours)
            assertNotNull(credentials.next(endpoint))
            assertTrue(credentials.keyProblems.value.isEmpty())
        }

    private fun TestScope.tokens(
        issuer: FakeIssuer,
        mirror: suspend (RelayEndpoint) -> String?,
    ): PrivacyPassTokens = testTokens(issuer, store, mirror)
}
