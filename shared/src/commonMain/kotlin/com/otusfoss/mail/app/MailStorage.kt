package com.otusfoss.mail.app

import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.core.storage.storedName
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.files.DownloadFolderException
import com.otusfoss.mail.feature.mailsettings.domain.StorageUse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/**
 * What each saved login takes on the device now, by login id, measured off the main thread; null
 * when the device cannot tell. See docs/storage.md.
 */
internal suspend fun MailServices.storageUse(): Map<String, StorageUse>? =
    withContext(Dispatchers.IO) {
        try {
            measureStorage()
        } catch (expected: CacheStorageException) {
            null
        } catch (expected: DownloadFolderException) {
            null
        } catch (expected: LoginStoreException) {
            null
        }
    }

private suspend fun MailServices.measureStorage(): Map<String, StorageUse> {
    val mail = cache.sizes()
    val files =
        stores.downloads
            .entries()
            .groupBy({ it.key.group }, { it.bytes })
            .mapValues { it.value.sum() }
    // Unlike logins(), this fails when the saved logins cannot be read.
    return notificationLogins().associate { login ->
        val kept = stores.images.cache
        val images = if (kept == null) 0L else kept.bytes(login.id) ?: throw DownloadFolderException("Cannot count")
        login.id to StorageUse((mail[login.id] ?: 0L) + images, files[storedName(login.id)] ?: 0L)
    }
}
