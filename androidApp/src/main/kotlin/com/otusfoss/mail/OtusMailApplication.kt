package com.otusfoss.mail

import android.app.Application
import android.content.Context
import androidx.work.Configuration
import com.otusfoss.core.accounts.data.SignInClient
import com.otusfoss.core.accounts.data.fastmail
import com.otusfoss.core.avatar.FileAvatarStore
import com.otusfoss.core.jmap.login.AndroidLoginStore
import com.otusfoss.core.jmap.login.AppLoginOffers
import com.otusfoss.core.jmap.login.OtusApp
import com.otusfoss.core.jmap.push.PushSubscriptions
import com.otusfoss.core.storage.KeystoreTextCipher
import com.otusfoss.core.storage.PreferenceMap
import com.otusfoss.core.storage.SealedMapStore
import com.otusfoss.core.storage.StringMapStore
import com.otusfoss.core.storage.TextCipher
import com.otusfoss.mail.app.BrowserSignIn
import com.otusfoss.mail.app.MailDeviceStores
import com.otusfoss.mail.app.MailPickers
import com.otusfoss.mail.app.MailPlatform
import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.app.NightlyUpdates
import com.otusfoss.mail.app.trimCache
import com.otusfoss.mail.core.cache.SealedMailCache
import com.otusfoss.mail.core.cache.SqlMailCache
import com.otusfoss.mail.core.files.FileDownloadFolder
import com.otusfoss.mail.core.messages.domain.DevicePrivacy
import com.otusfoss.mail.core.relay.data.AndroidRelayTokenStore
import com.otusfoss.mail.core.remoteimages.data.FileRemoteImageCache
import com.otusfoss.mail.core.remoteimages.data.REMOTE_IMAGES_FOLDER
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.contacts.data.contactPhotoFiles
import com.otusfoss.mail.feature.notifications.domain.MailPush
import com.otusfoss.mail.feature.updates.domain.ReleaseChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * Owns process-wide services, so activity recreation does not open new network clients. It also
 * gives WorkManager its configuration, so WorkManager starts on first use instead of at launch.
 * Open so the tests' application can start as a device that has finished the first run.
 */
open class OtusMailApplication :
    Application(),
    Configuration.Provider {
    override val workManagerConfiguration: Configuration
        get() =
            Configuration
                .Builder()
                .setWorkerFactory(MailWorkerFactory { services.connectionUpkeep.workStarts() })
                .build()

    /**
     * Seals the mail cache and the device stores; see docs/storage.md. One per process, so the
     * key is read from the Keystore once.
     */
    val storageCipher: TextCipher by lazy { KeystoreTextCipher(this) }

    val stores: MailDeviceStores by lazy {
        // The cache of releases that kept mail unsealed. Sync fills the sealed one again.
        deleteDatabase(UNSEALED_CACHE_DATABASE)
        // Built with the other sealed stores, so the first start takes in what an unsealed release saved.
        pushStore
        MailDeviceStores.named(
            { name, commit -> sealedPreferences(name, commit) },
            SealedMailCache(SqlMailCache(mailCacheDriver(this, CACHE_DATABASE)), storageCipher),
            // Matches the `files-path` in `res/xml/shared_files.xml`, so Open can lend these files.
            FileDownloadFolder(File(filesDir, "attachments").absolutePath),
            FileDownloadFolder(File(filesDir, "date-model").absolutePath),
            AndroidNotificationPreviewStore(this),
            imageCache = remoteImageCache,
            cipher = storageCipher,
        )
    }

    /** Names kept from the first release so saved accounts keep working. */
    internal val logins: AndroidLoginStore by lazy {
        AndroidLoginStore(this, preferencesName = "otus_accounts", keyAlias = "otus.account.credentials")
    }

    /**
     * Images the relay route fetched, sealed like the other stores and kept out of backups like the
     * attachments. A login no longer saved keeps none, so a late fetch cannot bring a removed
     * account's images back.
     */
    private val remoteImageCache: FileRemoteImageCache by lazy {
        val root = File(filesDir, REMOTE_IMAGES_FOLDER).absolutePath
        FileRemoteImageCache(root, storageCipher, loginExists = { loginId -> logins.logins().any { it.id == loginId } })
    }

    /**
     * The device store [name], sealed. What a release before sealing saved in it is taken in only
     * when the store is built on the device's first start with a key; see `SealedMapStore`.
     */
    fun sealedPreferences(
        name: String,
        commit: Boolean = false,
    ): StringMapStore = SealedMapStore(mailPreferences(this, name, commit), storageCipher, name)

    val services: MailServices by lazy {
        MailServices(
            logins,
            avatarStore = FileAvatarStore(File(cacheDir, "avatars-v1").absolutePath),
            contactPhotoFiles = contactPhotoFiles(File(cacheDir, "contact-photos-v1").absolutePath, storageCipher),
            stores = stores,
            pickers =
                MailPickers(
                    AndroidSignatureImages(photoPicker),
                    attachmentFiles,
                    AndroidSavedFiles(this),
                    printer,
                    AndroidAvatarPhotos(photoPicker),
                    fileExport,
                ),
            host =
                MailPlatform(
                    NightlyUpdates(installer = AndroidUpdateInstaller(this)),
                    DevicePrivacy(screen = true, keyboard = true),
                    wakeOutbox = { OutboxWorker.wake(this, it) },
                    instantPush = instantPush,
                    categoriesOn = { behavior.behavior.list.categories.enabled },
                    alerts = MailNotifications(this),
                    network = AndroidNetworkCost(this),
                    networkReturns = networkReturns(),
                    readBehavior = { behavior.behavior.read },
                    relayTokens = AndroidRelayTokenStore(this),
                    wakeImages = { ImagePrefetchWorker.wake(this, it) },
                    wakeReminders = { ReminderWorker.wake(this, it) },
                    trackForwards = BuildConfig.CHANNEL == ReleaseChannel.Dev.name,
                    calendar = AndroidPhoneCalendar(this),
                    calendarLogins = AppLoginOffers(this, OtusApp.Calendar),
                    savedBehavior = { behavior },
                    signIn = browserSignIn(),
                ),
        )
    }

    /**
     * The saved inbox behavior, for the process like the toasts, so a send that finishes after the
     * activity was recreated records its From address on top of the current settings.
     */
    val behavior: MailBehaviorState by lazy { MailBehaviorState(AndroidMailBehaviorStore(this)) }

    val photoPicker: AndroidPhotoPicker by lazy { AndroidPhotoPicker(this) }

    val attachmentFiles: AndroidAttachmentFiles by lazy { AndroidAttachmentFiles(this) }

    /** The save dialog needs the activity in front, which attaches itself here. */
    val fileExport: AndroidFileExport by lazy { AndroidFileExport(this) }

    /** The print dialog needs the activity in front, which attaches itself here. */
    val printer: AndroidMessagePrinter by lazy { AndroidMessagePrinter() }

    /** A provider's page opens over the activity in front, which attaches itself here. */
    val signInBrowser: AndroidSignInBrowser by lazy { AndroidSignInBrowser() }

    /** The waiting sign-in is written before the browser opens, since Android may end Mail behind it. */
    private fun browserSignIn(): BrowserSignIn =
        BrowserSignIn(
            SignInClient(
                "Otus Mail",
                redirectScheme = BuildConfig.APPLICATION_ID,
                declared = listOfNotNull(fastmail(BuildConfig.FASTMAIL_CLIENT_ID)),
            ),
            signInBrowser,
            sealedPreferences("sign_in", commit = true),
        )

    val instantPush: AndroidInstantPush by lazy { AndroidInstantPush(this) }

    /** One per process, so its lock covers the push service, the workers, and the settings page. */
    val push: PushSubscriptions by lazy {
        services.pushSubscriptions(pushStore, deviceClientId(), MailPush.Changes)
    }

    private val pushStore: StringMapStore by lazy { sealedPreferences("push") }

    /**
     * Work that outlives any screen, such as cache upkeep. It ends with the process, and the tests'
     * application ends it with each test, whose process runs on.
     */
    internal val processScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        MailNotifications(this).createChannels()
        NewMailWorker.schedule(this)
        processScope.launch { services.trimCache() }
        processScope.launch { followNetwork() }
    }

    private fun followNetwork() = AndroidNetworkChanges(services.connectionUpkeep::networkChanged).follow(this)

    /**
     * Tells this app's push subscriptions apart from those of other apps and devices (RFC 8620,
     * section 7.2). A random id, kept until the app's data is cleared.
     */
    private fun deviceClientId(): String {
        val stored = PreferenceMap(this, "otus_mail_device")
        val existing = stored.read()[DEVICE_ID]
        if (existing != null) return existing
        val created = "otus-mail-${UUID.randomUUID()}"
        stored.write(mapOf(DEVICE_ID to created))
        return created
    }

    private companion object {
        const val DEVICE_ID = "deviceClientId"
        const val CACHE_DATABASE = "otus_mail_sealed_cache.db"
        const val UNSEALED_CACHE_DATABASE = "otus_mail_cache.db"
    }
}

/** The shared preferences file of the device store [name]; each store keeps its own. */
internal fun mailPreferences(
    context: Context,
    name: String,
    commit: Boolean = false,
): PreferenceMap = PreferenceMap(context, "otus_mail_$name", commit)
