package com.otusfoss.mail.core.settings.data

import com.otusfoss.core.storage.InMemoryKeyValueStore
import com.otusfoss.mail.core.settings.domain.MailBehavior
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the current build saves reads back unchanged. */
class MailBehaviorRoundTripTest {
    @Test
    fun everyChangedSettingSurvivesReopeningTheStore() {
        val values = InMemoryKeyValueStore()
        KeyValueMailBehaviorStore(values).write(changedBehavior)
        assertEquals(changedBehavior, KeyValueMailBehaviorStore(values).read())
    }

    @Test
    fun nothingSavedReadsAsTheDefaults() =
        // A store that never saved anything has not finished the first run.
        assertEquals(MailBehavior(onboarded = false), KeyValueMailBehaviorStore(InMemoryKeyValueStore()).read())
}
