package com.otusfoss.mail.app

import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.core.storage.storedName
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.files.InMemoryDownloadFolder
import com.otusfoss.mail.core.files.StoredKey
import com.otusfoss.mail.core.files.write
import com.otusfoss.mail.core.remoteimages.data.InMemoryRemoteImageCache
import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.ImageType
import com.otusfoss.mail.core.remoteimages.domain.RemoteImageCache
import com.otusfoss.mail.feature.mailsettings.domain.StorageUse
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MailStorageTest {
    private val logins =
        InMemoryLoginStore().apply {
            for (name in listOf("ada", "bob")) {
                save(JmapLogin(name, "https://mail.example.org/jmap/session", "$name@example.org", name), "secret")
            }
        }

    @Test
    fun eachAccountCountsItsOwnMailPicturesAndFiles() =
        runTest {
            val cache = InMemoryMailCache()
            cache.write("ada") { put(CacheKind.Body, "1", "x".repeat(100)) }
            val images = InMemoryRemoteImageCache()
            images.write("ada", "https://example.org/a.png", CachedImage(ByteArray(20), ImageType.Png))
            val downloads = InMemoryDownloadFolder()
            downloads.write(StoredKey(storedName("bob"), "1"), "report.pdf") { append -> append(ByteArray(7)) }
            downloads.write(StoredKey(storedName("bob"), "2"), "photo.png") { append -> append(ByteArray(3)) }

            val stores = MailDeviceStores(cache = cache, downloads = downloads, images = ImageStores(cache = images))
            val use = MailServices(logins, stores = stores).storageUse()

            assertEquals(mapOf("ada" to StorageUse(120, 0), "bob" to StorageUse(0, 10)), use)
        }

    @Test
    fun picturesThatCannotBeCountedLeaveTheSizesUnknown() =
        runTest {
            val uncounted =
                object : RemoteImageCache by InMemoryRemoteImageCache() {
                    override suspend fun bytes(loginId: String): Long? = null
                }
            val stores = MailDeviceStores(images = ImageStores(cache = uncounted))

            assertNull(MailServices(logins, stores = stores).storageUse())
        }

    @Test
    fun loginsThatCannotBeReadLeaveTheSizesUnknown() =
        runTest {
            val unreadable =
                object : LoginStore by logins {
                    override fun logins(): List<JmapLogin> = throw LoginStoreException("locked")
                }
            assertNull(MailServices(unreadable).storageUse())
        }
}
