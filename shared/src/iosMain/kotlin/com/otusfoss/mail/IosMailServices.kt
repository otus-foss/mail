package com.otusfoss.mail

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.otusfoss.core.avatar.FileAvatarStore
import com.otusfoss.core.jmap.login.IosLoginStore
import com.otusfoss.core.storage.FileMapStore
import com.otusfoss.core.storage.KeychainTextCipher
import com.otusfoss.core.storage.SealedMapStore
import com.otusfoss.core.storage.privateFolder
import com.otusfoss.mail.app.MailDeviceStores
import com.otusfoss.mail.app.MailPlatform
import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.core.cache.MailDatabase
import com.otusfoss.mail.core.cache.SealedMailCache
import com.otusfoss.mail.core.cache.SqlMailCache
import com.otusfoss.mail.core.files.FileDownloadFolder
import com.otusfoss.mail.core.relay.data.IosRelayTokenStore
import com.otusfoss.mail.core.remoteimages.data.FileRemoteImageCache
import com.otusfoss.mail.core.remoteimages.data.REMOTE_IMAGES_FOLDER
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.contacts.data.contactPhotoFiles
import com.otusfoss.mail.feature.notifications.domain.InstantPush
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSSearchPathDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask

/**
 * The saved Mail settings, one for the process, so the screen and the mail services that run
 * without it, such as push, read the same settings.
 */
internal val iosMailBehavior: MailBehaviorState by lazy { MailBehaviorState(IosMailBehaviorStore()) }

internal fun iosMailServices(push: InstantPush?): MailServices {
    val cacheDirectory = userDirectory(NSCachesDirectory)
    val supportDirectory = userDirectory(NSApplicationSupportDirectory)
    // iOS may empty Caches when space runs low, so the mail kept for offline use stays out of it.
    val cacheFolder = privateFolder("cache")
    deleteUnsealedCache(cacheDirectory)
    // One per process, so the keys are read from the Keychain once.
    val cipher = KeychainTextCipher()
    // The Keychain service keeps the name of the first release.
    val logins = IosLoginStore(storeFile("accounts"), service = "otus.mail.account")
    // A login no longer saved keeps no image, so a late fetch cannot bring a removed account's back.
    val remoteImages =
        FileRemoteImageCache(
            "$supportDirectory/$REMOTE_IMAGES_FOLDER",
            cipher,
            loginExists = { loginId -> logins.logins().any { it.id == loginId } },
        )
    return MailServices(
        logins,
        avatarStore = FileAvatarStore("$cacheDirectory/avatars-v1", cipher),
        contactPhotoFiles = contactPhotoFiles("$cacheDirectory/contact-photos-v1", cipher),
        stores =
            MailDeviceStores.named(
                // Sealed from the start, so there is nothing to take in and the key can wait for a read.
                { name, _ -> SealedMapStore(FileMapStore(storeFile(name)), cipher, name, adoptsUnsealed = false) },
                SealedMailCache(SqlMailCache(cacheDriver(cacheFolder)), cipher),
                FileDownloadFolder("$supportDirectory/attachments"),
                FileDownloadFolder("$supportDirectory/date-model"),
                imageCache = remoteImages,
                cipher = cipher,
            ),
        host =
            MailPlatform(
                instantPush = push,
                categoriesOn = { iosMailBehavior.behavior.list.categories.enabled },
                network = IosNetworkCost(),
                readBehavior = { iosMailBehavior.behavior.read },
                relayTokens = IosRelayTokenStore(),
                savedBehavior = { iosMailBehavior },
            ),
    )
}

/**
 * The file of store [name]. User defaults go into backups, so what names people, addresses, folders
 * or accounts is kept in files that stay out of them.
 */
internal fun storeFile(name: String): String = "${privateFolder("stores")}/$name"

/** The path of the app's [directory], such as its Caches. */
private fun userDirectory(directory: NSSearchPathDirectory): String =
    NSSearchPathForDirectoriesInDomains(directory, NSUserDomainMask, true).first() as String

/** The cache of releases that kept mail unsealed, in Caches. Sync fills the sealed one again. */
private fun deleteUnsealedCache(directory: String) =
    listOf("", "-wal", "-shm").forEach { suffix ->
        SystemFileSystem.delete(Path(directory, "otus_mail_cache.db$suffix"), mustExist = false)
    }

/** In a folder of Application Support that stays out of backups and that iOS does not empty. */
private fun cacheDriver(directory: String) =
    NativeSqliteDriver(
        MailDatabase.Schema,
        "otus_mail_sealed_cache.db",
        onConfiguration = { config -> config.copy(extendedConfig = config.extendedConfig.copy(basePath = directory)) },
    )
