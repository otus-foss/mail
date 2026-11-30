package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.ImageType
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InMemoryRemoteImageCacheTest {
    private val image = CachedImage(byteArrayOf(1, 2, 3), ImageType.Gif)

    @Test
    fun keepsTheContractsAccountRules() =
        runTest {
            val logins = mutableSetOf("alice", "bob")
            val cache = InMemoryRemoteImageCache { it in logins }
            assertTrue(cache.write("alice", URL, image))
            assertTrue(cache.write("bob", URL, image))
            assertNull(cache.read("carol", URL))
            cache.forget("alice")
            assertFalse(cache.contains("alice", URL))
            assertFalse(cache.write("alice", URL, image))
            logins -= "bob"
            assertFalse(cache.write("bob", "$URL?2", image))
            assertTrue(cache.contains("bob", URL))
        }

    private companion object {
        const val URL = "https://img.example.com/a.gif"
    }
}
