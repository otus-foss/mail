package com.otusfoss.mail.app

import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.relay.data.InMemoryRelayTokenStore
import com.otusfoss.mail.core.remoteimages.data.InMemoryRemoteImageCache
import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.FetchProgress
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import com.otusfoss.mail.core.remoteimages.domain.ImageType
import com.otusfoss.mail.core.remoteimages.domain.MAX_MESSAGE_IMAGE_BYTES
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The relay route's cache and relay as `MailServices` builds them. */
class RemoteImageWiringTest {
    private val ada = JmapLogin("ada", "https://mail.example.org/jmap/session", "ada@example.org", "Ada")
    private val bob = JmapLogin("bob", "https://mail.example.com/jmap/session", "bob@example.com", "Bob")
    private val logins = InMemoryLoginStore().apply { save(ada, "secret") }
    private val image = CachedImage(byteArrayOf(1, 2, 3), ImageType.Png)
    private val cache = InMemoryRemoteImageCache()
    private val services = MailServices(logins, stores = MailDeviceStores(images = ImageStores(cache = cache)))

    @Test
    fun startingForgetsTheImagesOfLoginsNoLongerSaved() =
        runTest {
            cache.write("ada", URL, image)
            cache.write("bob", URL, image)

            services.trimCache()

            assertTrue(cache.contains("ada", URL))
            assertFalse(cache.contains("bob", URL))
        }

    @Test
    fun removingAnAccountDeletesItsImagesAndRefusesLaterOnes() =
        runTest {
            logins.save(bob, "secret")
            cache.write("ada", URL, image)
            cache.write("bob", URL, image)

            services.accounts.remove("ada")

            assertFalse(cache.contains("ada", URL))
            assertFalse(cache.write("ada", URL, image))
            assertTrue(cache.contains("bob", URL))
        }

    @Test
    fun theDirectRouteFetchesNothing() =
        runTest {
            val relay = ImageRelay({ ReadBehavior() }, InMemoryRelayTokenStore(), null, this)

            val results = relay.fetchAll("ada", listOf(URL), MAX_MESSAGE_IMAGE_BYTES, FetchProgress.None)

            assertEquals(mapOf(URL to ImageFetch.Failed(FetchFailure.RelayUnavailable)), results)
        }

    private companion object {
        const val URL = "https://img.example.com/a.png"
    }
}
