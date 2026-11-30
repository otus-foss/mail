package com.otusfoss.mail.core.settings.domain

import kotlin.test.Test
import kotlin.test.assertEquals

/** Values builds before the shared mailbox model saved still read as the same pins and pills. */
class StoredRoleValuesTest {
    @Test
    fun aRoleThisVersionHasNoNameForKeepsItsStoredValue() {
        val important = InboxPill.fromStorageValue("role:important")
        assertEquals(InboxPill.OtherRole("important"), important)
        assertEquals("role:important", important?.storageValue)
    }
}
