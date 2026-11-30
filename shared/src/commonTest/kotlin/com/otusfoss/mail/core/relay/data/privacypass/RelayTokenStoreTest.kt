package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.domain.RelayKeyProblem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RelayTokenStoreTest {
    @Test
    fun keepsTheTokensOfARecordWithAProblemItDoesNotKnow() {
        val text = """{"tokens":{"ab":["t1","t2"]},"problem":"from_a_later_version","checked_at":5}"""

        val record = assertNotNull(RelayTokenStore.value.decode(text))

        assertEquals(mapOf("ab" to listOf("t1", "t2")), record.tokens)
        assertNull(record.problem)
        assertEquals(5, record.checkedAt)
    }

    @Test
    fun readsWhatItWrites() {
        val record =
            RelayTokenRecord(mapOf("ab" to listOf("t")), mapOf("ab" to 1), setOf("ab"), RelayKeyProblem.TooManyKeys, 9)
        val text = RelayTokenStore.value.encode(record)

        assertEquals(record, RelayTokenStore.value.decode(text))
        assertTrue("\"too_many_keys\"" in text)
    }

    @Test
    fun addsNoEmptyListForAnEmptyBatch() {
        val record = RelayTokenRecord(tokens = mapOf("ab" to listOf("t")), confirmed = setOf("ab"))

        assertEquals(record, record.withTokens("cd", emptyList()))
    }
}
