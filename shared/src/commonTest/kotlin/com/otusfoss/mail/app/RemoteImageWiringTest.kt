package com.otusfoss.mail.app

import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginSecret
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.mail.core.remoteimages.data.InMemoryRemoteImageCache
import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.ImageType
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The relay route's image cache as `MailServices` keeps it: swept at start, and emptied with an account. */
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
    fun startingKeepsEveryImageWhenTheSavedLoginsCannotBeRead() =
        runTest {
            cache.write("ada", URL, image)
            val unreadable =
                MailServices(UnreadableLogins, stores = MailDeviceStores(images = ImageStores(cache = cache)))

            unreadable.trimCache()

            assertTrue(cache.contains("ada", URL))
        }

    @Test
    fun startingKeepsEveryImageWhenNoLoginIsSaved() =
        runTest {
            cache.write("ada", URL, image)
            logins.remove("ada")

            services.trimCache()

            assertTrue(cache.contains("ada", URL))
        }

    /** A login store whose list cannot be read, as before the first unlock. */
    private object UnreadableLogins : LoginStore {
        override fun logins(): List<JmapLogin> = throw LoginStoreException("locked")

        override fun secret(id: String): LoginSecret = throw LoginStoreException("locked")

        override fun save(
            login: JmapLogin,
            secret: String,
        ) = throw LoginStoreException("locked")

        override fun replaceSecret(
            id: String,
            expected: String,
            secret: String,
        ): Boolean = false

        override fun remove(id: String) = throw LoginStoreException("locked")
    }

    private companion object {
        const val URL = "https://img.example.com/a.png"
    }
}
