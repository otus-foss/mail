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

/** The directory rules and when a key's tokens may be spent. */
class KeyConsistencyTest {
    private val random = Random(11)
    private val spkis = List(8) { madeUpTokenKey(random) }
    private val ids = spkis.map { assertNotNull(TokenKey.of(it)).idText }
    private val start = Instant.fromEpochSeconds(1_800_000_000)

    @Test
    fun refusesADirectoryWithMoreThanThreeKeys() {
        val record =
            RelayTokenRecord(
                tokens = mapOf(ids[0] to listOf("t")),
                hasMirror = false,
                confirmed =
                    mapOf(ids[0] to 1),
            )

        val checked = record.withDirectory(directory(0, 1, 2, 3), start)

        assertEquals(RelayKeyProblem.TooManyKeys, checked.problem)
        assertTrue(checked.tokens.isEmpty())
        assertEquals(0, checked.usableCount(start))
    }

    @Test
    fun dropsTheTokensOfRetiredKeysAndRemembersNewOnes() {
        val record =
            RelayTokenRecord(
                tokens = mapOf(ids[0] to listOf("a"), ids[1] to listOf("b", "c")),
                seen = mapOf(ids[0] to 1, ids[1] to 2),
                hasMirror = false,
                confirmed = mapOf(ids[0] to 1, ids[1] to 1),
            )

        val checked = record.withDirectory(directory(1, 2), start)

        assertNull(checked.problem)
        assertEquals(mapOf(ids[1] to listOf("b", "c")), checked.tokens)
        assertEquals(setOf(ids[1]), checked.confirmed.keys)
        assertEquals(start.epochSeconds, checked.seen[ids[2]])
        assertEquals(setOf(ids[1], ids[2]), checked.seen.keys)
        assertEquals(2, checked.usableCount(start))
    }

    @Test
    fun refusesKeysThatComeFasterThanRotation() {
        val first = RelayTokenRecord().withDirectory(directory(0, 1, 2), start)
        val second = first.withDirectory(directory(3, 4, 5), start + 10.days)
        val third = second.withDirectory(directory(5, 6), start + 20.days)

        assertNull(second.problem)
        assertEquals(RelayKeyProblem.TooManyKeys, third.problem)
        assertNull(third.withDirectory(directory(6, 7), start + 45.days).problem)
    }

    @Test
    fun keepsTheMirrorsProblemAcrossDirectoryReads() {
        val record = RelayTokenRecord(hasMirror = true, mirrorProblem = RelayKeyProblem.KeyNotInMirror)

        assertEquals(RelayKeyProblem.KeyNotInMirror, record.withDirectory(directory(0), start).problem)
    }

    @Test
    fun confirmsKeysForADayWithAMirrorAndForGoodWithout() {
        val withMirror =
            RelayTokenRecord(
                tokens = mapOf(ids[0] to listOf("a")),
                hasMirror = true,
                confirmed =
                    mapOf(ids[0] to start.epochSeconds),
            )

        assertTrue(withMirror.isConfirmed(ids[0], start + 23.hours))
        assertFalse(withMirror.isConfirmed(ids[0], start + 1.days))
        assertEquals(0, withMirror.usableCount(start + 1.days))
        assertTrue(withMirror.copy(hasMirror = false).isConfirmed(ids[0], start + 100.days))
        assertFalse(withMirror.copy(hasMirror = null).isConfirmed(ids[0], start))
        assertFalse(withMirror.isConfirmed(ids[1], start))
    }

    private fun directory(vararg keys: Int): IssuerDirectory =
        assertNotNull(
            IssuerDirectory.parse(
                directoryJson(
                    keys.map {
                        spkis[it]
                    },
                ),
            ),
        )
}
