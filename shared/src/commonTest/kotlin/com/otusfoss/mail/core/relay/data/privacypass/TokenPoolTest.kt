package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.relay.domain.RelayKeyProblem
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class TokenPoolTest {
    private val store = DeviceStore(InMemoryStringMapStore(), RelayTokenStore)
    private val pool = TokenPool(store)
    private val now = Instant.fromEpochSeconds(1_800_000_000)

    @Test
    fun dropsAKeyWithItsLastToken() =
        runTest {
            store.write(
                mapOf(
                    "r" to
                        RelayTokenRecord(
                            tokens = mapOf("ab" to listOf("t")),
                            hasMirror = false,
                            confirmed = mapOf("ab" to 0),
                        ),
                ),
            )

            assertEquals("t", pool.take("r", forMirror = false, now))
            assertEquals(emptyMap(), store.read().getValue("r").tokens)
            assertNull(pool.take("r", forMirror = false, now))
        }

    @Test
    fun spendsTheOldestKeyFirstAndUncheckedKeysOnlyOnTheMirror() =
        runTest {
            val record =
                RelayTokenRecord(
                    tokens = mapOf("new" to listOf("n"), "old" to listOf("o"), "unchecked" to listOf("u")),
                    seen = mapOf("new" to 20, "old" to 10, "unchecked" to 1),
                    hasMirror = false,
                    confirmed = mapOf("new" to 0, "old" to 0),
                )
            store.write(mapOf("r" to record))

            assertEquals("o", pool.take("r", forMirror = false, now))
            assertEquals("n", pool.take("r", forMirror = false, now))
            assertNull(pool.take("r", forMirror = false, now))
            assertEquals("u", pool.take("r", forMirror = true, now))
        }

    @Test
    fun spendsNoTokenOfAKeyTheMirrorConfirmedMoreThanADayAgo() =
        runTest {
            val confirmedAt = now.epochSeconds - 86_400
            store.write(
                mapOf(
                    "r" to
                        RelayTokenRecord(
                            tokens = mapOf("ab" to listOf("t")),
                            hasMirror = true,
                            confirmed =
                                mapOf("ab" to confirmedAt),
                        ),
                ),
            )

            assertNull(pool.take("r", forMirror = false, now))
            assertEquals("t", pool.take("r", forMirror = true, now))
        }

    @Test
    fun showsProblemsAsItReadsAndWrites() =
        runTest {
            store.write(mapOf("r" to RelayTokenRecord(directoryProblem = RelayKeyProblem.TooManyKeys)))

            assertEquals(emptyMap(), pool.problems.value)
            pool.load()
            assertEquals(mapOf("r" to RelayKeyProblem.TooManyKeys), pool.problems.value)
            pool.update("r") { it.copy(directoryProblem = null) }
            assertEquals(emptyMap(), pool.problems.value)
        }
}
