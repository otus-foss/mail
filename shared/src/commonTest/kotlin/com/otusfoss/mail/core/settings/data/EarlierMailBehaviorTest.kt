package com.otusfoss.mail.core.settings.data

import com.otusfoss.core.storage.InMemoryKeyValueStore
import com.otusfoss.mail.core.categories.domain.InboxCategories
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.settings.domain.MailListLayout
import kotlin.test.Test
import kotlin.test.assertEquals

/** Settings saved by builds from before a setting or its current key existed. */
class EarlierMailBehaviorTest {
    private fun read(vararg saved: Pair<String, Any>) =
        KeyValueMailBehaviorStore(InMemoryKeyValueStore(saved.toMap())).read()

    @Test
    fun settingsSavedBeforeCategoriesAndTheMailListPageReadTheirDefaults() {
        assertEquals(InboxCategories(), read("read_later" to true).list.categories)
        assertEquals(MailListLayout(), read("read_later" to true).list.layout)
    }

    @Test
    fun eachEarlierImageValueOnItsOwnAsksForUnknownSenders() {
        mapOf("load_remote_images" to listOf("always", "known"), "remote_images" to listOf("known", "sometimes"))
            .forEach { (key, values) ->
                values.forEach { assertEquals(RemoteImages.Known, read(key to it).read.remoteImages, "$key=$it") }
            }
        assertEquals(emptyList(), read("load_remote_images" to "always").read.allowedSenders)
    }
}
