package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.domain.RelayKeyProblem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** The key mirror rules (protocol, "Key consistency"). */
class MirrorConsistencyTest {
    private val random = Random(12)
    private val spkis = List(5) { madeUpTokenKey(random) }
    private val ids = spkis.map { assertNotNull(TokenKey.of(it)).idText }
    private val now = Instant.fromEpochSeconds(1_800_000_000)
    private val past = now.epochSeconds - 10.days.inWholeSeconds
    private val recent = now.epochSeconds - 1.days.inWholeSeconds
    private val future = now.epochSeconds + 20.days.inWholeSeconds

    @Test
    fun confirmsTheDirectorysKeysWhenThereIsNoMirror() {
        val checked = RelayTokenRecord().withMirror(null, document(0 to past), now)

        assertEquals(false, checked.hasMirror)
        assertTrue(checked.isConfirmed(ids[0], now + 100.days))
        assertEquals(ids[0], checked.issuingKey(document(0 to past), now)?.idText)
    }

    @Test
    fun takesTheIssuingKeyFromTheMirror() {
        // The directory prefers the older key; the mirror's newest passed not-before wins.
        val directory = document(0 to past, 1 to recent)
        val mirror = document(0 to past, 1 to recent, 2 to future)

        val checked = RelayTokenRecord().withMirror(mirror, directory, now)

        assertNull(checked.problem)
        assertEquals(ids[0], directory.issuingKey(now)?.idText)
        assertEquals(ids[1], checked.issuingKey(directory, now)?.idText)
        assertTrue(checked.isConfirmed(ids[2], now))
        assertFalse(checked.isConfirmed(ids[2], now + 1.days))
    }

    @Test
    fun stopsUsingARelayWhoseDirectoryDisagreesOnTheIssuingKey() {
        val mirror = document(0 to past, 1 to recent)

        val missing = RelayTokenRecord().withMirror(mirror, document(0 to past), now)
        val moved = RelayTokenRecord().withMirror(mirror, document(0 to past, 1 to recent + 60), now)

        assertEquals(RelayKeyProblem.IssuingKeyMismatch, missing.problem)
        assertEquals(RelayKeyProblem.IssuingKeyMismatch, moved.problem)
        val later = RelayTokenRecord().withMirror(document(0 to past, 1 to future), document(0 to past), now)
        assertEquals(
            RelayKeyProblem.IssuingKeyMismatch,
            later.withIssuingCheck(document(0 to past), now + 21.days).problem,
        )
    }

    @Test
    fun refusesAMirrorWithMoreThanThreeKeysOrWithoutADirectoryKey() {
        val record =
            RelayTokenRecord(
                tokens = mapOf(ids[0] to listOf("t")),
                hasMirror = true,
                confirmed =
                    mapOf(ids[0] to now.epochSeconds),
            )

        val tooMany =
            record.withMirror(
                document(0 to past, 1 to past, 2 to past, 3 to future),
                document(0 to past),
                now,
            )
        val lacking = record.withMirror(document(0 to past), document(0 to past, 1 to future), now)

        assertEquals(RelayKeyProblem.TooManyKeys, tooMany.problem)
        assertEquals(RelayKeyProblem.KeyNotInMirror, lacking.problem)
        assertTrue(tooMany.tokens.isEmpty() && lacking.tokens.isEmpty())
        assertFalse(lacking.mirrorDue(listOf(ids[0]), now + 23.hours))
        assertTrue(lacking.mirrorDue(listOf(ids[0]), now + 1.days))
        assertNull(lacking.withMirror(document(0 to past, 1 to future), document(0 to past, 1 to future), now).problem)
    }

    @Test
    fun dropsKeysASuccessfulFetchNoLongerLists() {
        val record =
            RelayTokenRecord(
                tokens = mapOf(ids[0] to listOf("a"), ids[3] to listOf("b")),
                hasMirror = true,
                confirmed = mapOf(ids[0] to recent, ids[3] to recent),
            )

        val checked = record.withMirror(document(0 to past, 1 to future), document(0 to past), now)

        assertEquals(setOf(ids[0]), checked.tokens.keys)
        assertEquals(setOf(ids[0], ids[1]), checked.confirmed.keys)
    }

    @Test
    fun keepsKeysConfirmedWithinADayWhileTheMirrorIsDown() {
        val fetched =
            RelayTokenRecord(tokens = mapOf(ids[0] to listOf("a"))).withMirror(
                document(0 to past),
                document(0 to past),
                now,
            )

        val soon = fetched.withMirrorFailure(now + 20.hours)
        val late = fetched.withMirrorFailure(now + 25.hours)

        assertNull(soon.problem)
        assertEquals(1, soon.usableCount(now + 20.hours))
        assertEquals(RelayKeyProblem.MirrorUnreachable, late.problem)
        assertEquals(listOf("a"), late.tokens[ids[0]])
        assertNull(late.withMirror(document(0 to past), document(0 to past), now + 26.hours).problem)
    }

    @Test
    fun usesNoKeyBeforeTheFirstFetch() {
        val failed = RelayTokenRecord(tokens = mapOf(ids[0] to listOf("a"))).withMirrorFailure(now)

        assertEquals(RelayKeyProblem.MirrorUnreachable, failed.problem)
        assertEquals(0, RelayTokenRecord(tokens = mapOf(ids[0] to listOf("a"))).usableCount(now))
    }

    @Test
    fun fetchesTheMirrorWhenAKeyIsNewOrHalfADayPassed() {
        val fetched = RelayTokenRecord().withMirror(document(0 to past), document(0 to past), now)

        assertFalse(fetched.mirrorDue(listOf(ids[0]), now + 11.hours))
        assertTrue(fetched.mirrorDue(listOf(ids[0]), now + 12.hours))
        assertTrue(fetched.mirrorDue(listOf(ids[0], ids[1]), now))
        assertTrue(RelayTokenRecord().mirrorDue(listOf(ids[0]), now))
        assertTrue(RelayTokenRecord(hasMirror = false).mirrorDue(listOf(ids[0]), now))
    }

    private fun document(vararg keys: Pair<Int, Long>): IssuerDirectory =
        assertNotNull(IssuerDirectory.parse(directoryJson(keys.map { spkis[it.first] }, keys.map { it.second })))
}
