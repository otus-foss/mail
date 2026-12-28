package com.otusfoss.mail.app

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.core.storage.StringMapStore
import com.otusfoss.core.storage.TextCipher
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.datemodel.data.DateModelFile
import com.otusfoss.mail.core.dates.domain.DateDecision
import com.otusfoss.mail.core.dates.domain.MailDateStore
import com.otusfoss.mail.core.files.DownloadFolder
import com.otusfoss.mail.core.files.InMemoryDownloadFolder
import com.otusfoss.mail.core.mailbox.FolderKey
import com.otusfoss.mail.core.messages.domain.EmailChangeStore
import com.otusfoss.mail.core.messages.domain.RefusedMoveStore
import com.otusfoss.mail.core.messages.domain.RefusedMoves
import com.otusfoss.mail.core.messages.domain.WaitingDraft
import com.otusfoss.mail.core.messages.domain.WaitingDraftStore
import com.otusfoss.mail.core.newsletters.domain.SubscriptionKey
import com.otusfoss.mail.core.newsletters.domain.UnsubscribedStore
import com.otusfoss.mail.core.newsletters.domain.Unsubscriptions
import com.otusfoss.mail.core.relay.data.privacypass.RelayTokenRecord
import com.otusfoss.mail.core.relay.data.privacypass.RelayTokenStore
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.ReminderStore
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.PrefetchFacts
import com.otusfoss.mail.core.remoteimages.domain.PrefetchFactsStore
import com.otusfoss.mail.core.remoteimages.domain.PrefetchJob
import com.otusfoss.mail.core.remoteimages.domain.PrefetchQueueStore
import com.otusfoss.mail.core.remoteimages.domain.PrefetchStateStore
import com.otusfoss.mail.core.remoteimages.domain.RemoteImageCache
import com.otusfoss.mail.core.settings.domain.AddressPinStore
import com.otusfoss.mail.core.settings.domain.TemplateStore
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.core.storage.StoreSpec
import com.otusfoss.mail.feature.compose.domain.OutboxStore
import com.otusfoss.mail.feature.contacts.domain.ContactStore
import com.otusfoss.mail.feature.folders.domain.FolderChangeStore
import com.otusfoss.mail.feature.folders.domain.FolderColorStore
import com.otusfoss.mail.feature.folders.domain.FolderNudgeStore
import com.otusfoss.mail.feature.folders.domain.ReadLaterStore
import com.otusfoss.mail.feature.inbox.domain.SavedView
import com.otusfoss.mail.feature.inbox.domain.SavedViewStore
import com.otusfoss.mail.feature.notifications.domain.MailStateStore
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviewStore
import com.otusfoss.mail.feature.notifications.domain.forgetAccount
import kotlinx.serialization.json.JsonObject
import kotlin.time.Instant

/**
 * App-private settings and mail kept on this device only; null where a platform keeps none. The
 * [cache], the [downloads] folder of attachments and embedded pictures, and the relay route's [images] stay in memory
 * where a platform has no database, folder, or stores. [relayTokens] holds each image relay's
 * unspent Privacy Pass tokens. No account owns [views], the saved views, or [templates]. [reminders]
 * bring mail back at a time; see docs/reminders.md. [dates] holds what the user made of a mail's
 * dates, and [dateModel] is the optional model that finds more of them, which no account owns
 * either; see docs/dates.md. [cipher] seals the embedded pictures; without one, none is kept.
 */
class MailDeviceStores(
    val folders: FolderStores = FolderStores(),
    val addressPins: DeviceStore<String, List<String>>? = null,
    val cache: MailCache = InMemoryMailCache(),
    val alerts: AlertStores = AlertStores(),
    val contacts: DeviceStore<String, String>? = null,
    val waiting: WaitingStores = WaitingStores(),
    val downloads: DownloadFolder = InMemoryDownloadFolder(),
    val images: ImageStores = ImageStores(),
    val relayTokens: DeviceStore<String, RelayTokenRecord>? = null,
    val reminders: DeviceStore<MessageKey, Reminder>? = null,
    val dates: DeviceStore<MessageKey, DateDecision>? = null,
    val views: DeviceStore<String, SavedView>? = null,
    val unsubscribed: DeviceStore<SubscriptionKey, Instant> = DeviceStore(InMemoryStringMapStore(), UnsubscribedStore),
    val templates: DeviceStore<String, String>? = null,
    val dateModel: DateModelFile = DateModelFile(InMemoryDownloadFolder()),
    /** The account removals under way, which the next start finishes. */
    val removals: StringMapStore = InMemoryStringMapStore(),
    val cipher: TextCipher? = null,
) {
    /** The mailing lists the user left, which the Read view and the Subscriptions page share. */
    internal val unsubscriptions by lazy { Unsubscriptions(unsubscribed) }

    internal val refusedMoves by lazy { RefusedMoves(waiting.refused) }

    /**
     * What each store keeps of one login, dropped when its account is removed. Every store that
     * keeps something per login is here; the outbox, the waiting changes, and the waiting drafts
     * forget theirs with the outbox, the change queue, and the device drafts, the waiting folder changes with the
     * folder repository, the [reminders] with their own keeper, [dates] with theirs, which writes them on
     * the main thread, and the relay route's [images] with its queue, which owns their lock.
     */
    private val loginScoped: List<(String) -> Unit> =
        listOfNotNull(
            folders.readLater?.forgetting { it },
            folders.colors?.forgetting(FolderKey::accountId),
            folders.nudges?.forgetting { it },
            addressPins?.forgetting { it },
            alerts.previews?.let { store -> store::forgetAccount },
            contacts?.let { store -> { loginId: String -> store.update { ContactStore.forget(it, loginId) } } },
            alerts.mailStates?.forgetting { it },
            { loginId: String -> unsubscriptions.forget(loginId) },
            waiting.refused.forgetting { it },
        )

    /** Drops everything these stores keep for [loginId], when its account is removed. */
    fun forgetAccount(loginId: String) = loginScoped.forEach { it(loginId) }

    companion object {
        /**
         * The stores of a platform that keeps each in a string map [open] opens by name. A map
         * opened with `commit` writes at once.
         */
        fun named(
            open: (name: String, commit: Boolean) -> StringMapStore,
            cache: MailCache,
            downloads: DownloadFolder,
            models: DownloadFolder,
            notificationPreviews: NotificationPreviewStore? = null,
            imageCache: RemoteImageCache? = null,
            cipher: TextCipher? = null,
        ): MailDeviceStores {
            fun <K, V> opened(spec: StoreSpec<K, V>) = DeviceStore(open(spec.name, spec.commit), spec)
            return MailDeviceStores(
                FolderStores(
                    opened(ReadLaterStore),
                    opened(FolderColorStore),
                    opened(FolderNudgeStore),
                    opened(FolderChangeStore),
                ),
                opened(AddressPinStore),
                cache,
                AlertStores(notificationPreviews, opened(MailStateStore)),
                opened(ContactStore),
                WaitingStores(
                    opened(OutboxStore),
                    opened(EmailChangeStore),
                    opened(WaitingDraftStore),
                    opened(RefusedMoveStore),
                ),
                downloads,
                ImageStores(
                    opened(PrefetchQueueStore),
                    opened(PrefetchStateStore),
                    opened(PrefetchFactsStore),
                    imageCache,
                ),
                opened(RelayTokenStore),
                opened(ReminderStore),
                opened(MailDateStore),
                opened(SavedViewStore),
                opened(UnsubscribedStore),
                opened(TemplateStore),
                DateModelFile(models),
                open("removals", true),
                cipher,
            )
        }
    }
}

/** Forgets the entries whose key [loginOf] names the removed login. */
private fun <K, V> DeviceStore<K, V>.forgetting(loginOf: (K) -> String): (String) -> Unit =
    { loginId -> update { saved -> saved.filterKeys { loginOf(it) != loginId } } }

/**
 * Each folder's Read later role, color, and the nudges shown about it, and in [waiting] the folder
 * renames and moves that wait for the server.
 */
class FolderStores(
    val readLater: DeviceStore<String, String>? = null,
    val colors: DeviceStore<FolderKey, String>? = null,
    val nudges: DeviceStore<String, List<String>>? = null,
    val waiting: DeviceStore<String, List<JsonObject>>? = null,
)

/**
 * What new-mail alerts keep: [previews], what each may show, only where alerts can show message
 * content, and [mailStates], each login's Email state from the last new-mail check.
 */
class AlertStores(
    val previews: NotificationPreviewStore? = null,
    val mailStates: DeviceStore<String, String>? = null,
)

/**
 * What the relay route keeps: its queue of [jobs], each login's `Email` [states] it follows, its
 * [facts], and the [cache] of fetched images, null until the platform supplies one.
 */
class ImageStores(
    val jobs: DeviceStore<MessageKey, PrefetchJob> = DeviceStore(InMemoryStringMapStore(), PrefetchQueueStore),
    val states: DeviceStore<String, String> = DeviceStore(InMemoryStringMapStore(), PrefetchStateStore),
    val facts: DeviceStore<String, PrefetchFacts> = DeviceStore(InMemoryStringMapStore(), PrefetchFactsStore),
    val cache: RemoteImageCache? = null,
)

/**
 * What waits on the device until the server has it: messages in [outbox], marks and moves in
 * [changes], and drafts written while the server could not be reached in [drafts]. [refused]
 * counts the moves the server would not make, until Mail has said so.
 */
class WaitingStores(
    val outbox: DeviceStore<String, String>? = null,
    val changes: DeviceStore<String, Map<String, JsonObject>>? = null,
    val drafts: DeviceStore<String, WaitingDraft>? = null,
    val refused: DeviceStore<String, Int> = DeviceStore(InMemoryStringMapStore(), RefusedMoveStore),
)
