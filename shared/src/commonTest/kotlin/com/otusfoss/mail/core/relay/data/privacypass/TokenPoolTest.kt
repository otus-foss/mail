package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.relay.domain.RelayKeyProblem
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TokenPoolTest {
    private val store = DeviceStore(InMemoryStringMapStore(), RelayTokenStore)
    private val pool = TokenPool(store)

    @Test
    fun dropsAKeyWithItsLastToken() =
        runTest {
            store.write(mapOf("r" to RelayTokenRecord(tokens = mapOf("ab" to listOf("t")), confirmed = setOf("ab"))))

            assertEquals("t", pool.take("r", forMirror = false))
            assertEquals(emptyMap(), store.read().getValue("r").tokens)
            assertNull(pool.take("r", forMirror = false))
        }

    @Test
    fun spendsTheOldestKeyFirstAndUncheckedKeysOnlyOnTheMirror() =
        runTest {
            val record =
                RelayTokenRecord(
                    tokens = mapOf("new" to listOf("n"), "old" to listOf("o"), "unchecked" to listOf("u")),
                    seen = mapOf("new" to 20, "old" to 10, "unchecked" to 1),
                    confirmed = setOf("new", "old"),
                )
            store.write(mapOf("r" to record))

            assertEquals("o", pool.take("r", forMirror = false))
            assertEquals("n", pool.take("r", forMirror = false))
            assertNull(pool.take("r", forMirror = false))
            assertEquals("u", pool.take("r", forMirror = true))
        }

    @Test
    fun showsProblemsAsItReadsAndWrites() =
        runTest {
            store.write(mapOf("r" to RelayTokenRecord(problem = RelayKeyProblem.TooManyKeys)))

            assertEquals(emptyMap(), pool.problems.value)
            pool.load()
            assertEquals(mapOf("r" to RelayKeyProblem.TooManyKeys), pool.problems.value)
            pool.update("r") { it.copy(problem = null) }
            assertEquals(emptyMap(), pool.problems.value)
        }
}
