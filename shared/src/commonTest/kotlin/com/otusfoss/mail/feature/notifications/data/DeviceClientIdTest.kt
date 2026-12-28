package com.otusfoss.mail.feature.notifications.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class DeviceClientIdTest {
    @Test
    fun eachLoginGetsItsOwnIdThatStaysTheSame() {
        val secret = "0b9f6a52-4a4f-4f0e-9c55-9e0f4a0b7c11"
        val ada = deviceClientId("otus-mail-", secret, "ada https://a.example/jmap/session")
        val bob = deviceClientId("otus-mail-", secret, "bob https://b.example/jmap/session")
        assertNotEquals(ada, bob)
        assertEquals(ada, deviceClientId("otus-mail-", secret, "ada https://a.example/jmap/session"))
        assertNotEquals(ada, deviceClientId("otus-mail-", "another-install", "ada https://a.example/jmap/session"))
        assertTrue(Regex("otus-mail-[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}").matches(ada), ada)
    }

    /** RFC 4231, test case 2. */
    @Test
    fun theMacIsHmacSha256() {
        assertEquals(
            "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843",
            hmacSha256("Jefe".encodeToByteArray(), "what do ya want for nothing?".encodeToByteArray()).toHexString(),
        )
    }
}
