package com.otusfoss.mail.core.messages.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class OwnAddressesTest {
    private fun own(vararg addresses: String) = OwnAddresses(mapOf("ada" to addresses.toList()))

    @Test
    fun theSameAddressesReadAgainAreEqual() {
        assertEquals(own("ada@home.test", "ada@work.test"), own("Ada@Work.test", "ada@home.test"))
        assertNotEquals(own("ada@home.test"), own("ada@home.test", "ada@work.test"))
    }
}
