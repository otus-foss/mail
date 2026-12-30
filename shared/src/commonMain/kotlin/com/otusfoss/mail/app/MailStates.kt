package com.otusfoss.mail.app

import com.otusfoss.core.accounts.data.LoginOfferedAccounts
import com.otusfoss.core.accounts.domain.ownAddresses
import com.otusfoss.core.accounts.presentation.AccountsState
import com.otusfoss.core.avatar.AvatarOptions
import com.otusfoss.core.avatar.avatarOptions
import com.otusfoss.core.avatar.ui.presentation.OwnAvatarsState
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.settings.presentation.ContributorsState
import com.otusfoss.mail.core.codes.presentation.CodeEnds
import com.otusfoss.mail.core.datemodel.presentation.DateModelStatus
import com.otusfoss.mail.core.dates.presentation.DateEvents
import com.otusfoss.mail.core.dates.presentation.forgetAnswers
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.data.AvatarAddressBook
import com.otusfoss.mail.core.messages.domain.AddressBook
import com.otusfoss.mail.core.messages.domain.DevicePrivacy
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.presentation.MailEdits
import com.otusfoss.mail.core.messages.presentation.MoveToasts
import com.otusfoss.mail.core.settings.presentation.AddressPinsState
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.feature.folders.presentation.components.folderActions
import com.otusfoss.mail.feature.inbox.presentation.SavedViewsState
import com.otusfoss.mail.feature.mailsettings.data.JmapDefaultCalendars
import com.otusfoss.mail.feature.mailsettings.presentation.DefaultCalendarState
import com.otusfoss.mail.feature.mailsettings.presentation.ImageRouteState
import com.otusfoss.mail.feature.mailsettings.presentation.StorageState
import com.otusfoss.mail.feature.notifications.presentation.NotificationSettingsState
import com.otusfoss.mail.feature.outofoffice.presentation.OutOfOfficeState
import com.otusfoss.mail.feature.read.presentation.ReadRelay
import com.otusfoss.mail.feature.read.presentation.components.key
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first

/**
 * State holders that outlive a single page, by feature: [folders], [list], [contacts], [compose],
 * and [reading], with the accounts and settings they share. One per composition of [App].
 * [chooseScope] chooses whose mail the pages show, as the sidebar and the inbox's account switcher
 * do; [dates] is the user's date format now, for dates in notices and toasts.
 */
internal class MailStates(
    private val services: MailServices,
    settings: SharedSettings,
    scope: CoroutineScope,
    val behavior: MailBehaviorState,
    private val chosenScope: () -> MailScopeChoice,
    val chooseScope: (MailScopeChoice) -> Unit,
    dates: () -> DateFormatter,
) {
    /** Work that outlives a screen, such as a toast's Retry. */
    val work: CoroutineScope get() = services.work

    /** The people search Write and the rule sheets suggest from, with each person's avatar. */
    val addressBook: AddressBook by lazy {
        AvatarAddressBook(services.addressBook, services.avatars, behavior::avatarOptions)
    }

    /** Whose mail the pages show. A removed account's choice falls back to every account. */
    val mailScope: MailScopeChoice
        get() = chosenScope().within(accounts.accounts.map { it.id })

    /**
     * The changes the user makes to mail, which every list and Read view shows at once. An Undo or
     * Retry can outlive this screen, so it reloads through [MailServices.serverChanges], which the
     * screen shown by then follows.
     */
    val edits: MailEdits = MailEdits(services.writer, scope, services.moveToasts, services.serverChanges::changed)

    val folders: FolderStates = FolderStates(services, scope, behavior, edits)

    val list: ListStates = ListStates(services, scope, behavior, edits, folders, dates) { mailScope }

    val contacts =
        ContactStates(
            services,
            behavior,
            ownAddresses = {
                accounts.accounts
                    .flatMap { it.ownAddresses }
                    .map { EmailAddressKey(it) }
                    .toSet()
            },
        ) { list.refreshAll() }

    val views = SavedViewsState(services.stores.views)

    val addressPins = AddressPinsState(services.stores.addressPins)

    /** The templates Write inserts and Settings edits. */
    val templates = TemplatesState(services.stores.templates)

    /** How long each account's mail stays on the device; a shorter time trims in [work]. */
    val storage = StorageState(behavior, services::storageUse, services::trimMail, services.work)

    /** Where each account's new events go, its default calendar. */
    val defaultCalendars =
        DefaultCalendarState(
            JmapDefaultCalendars(services.connections),
            services.work,
            services.moveToasts.toasts,
            services.dates.events::forgetAnswers,
        )

    /** The newsletters page's rows, kept while the app runs. */
    val subscriptions =
        subscriptionsState(services, behavior) { accounts.accounts.map { it.id }.toSet() }

    fun cachedShipment(message: MailMessage) = services.bodies.cachedShipment(message)

    /** When the one-time codes in mail end, for the rows and the Read view. */
    val codeEnds = CodeEnds({ behavior.behavior.read.findDates }) { services.dates.kept.codeLifetime(it.key) }

    /** The dates in mail and which of them are in the calendar, for the rows' date pills. */
    val dateEvents: DateEvents get() = services.dates.events

    /** Where the optional model that finds more dates stands. */
    val dateModel: DateModelStatus get() = services.dates.model.status

    val trackForwards: Boolean get() = services.trackForwards
    val devicePrivacy: DevicePrivacy get() = services.devicePrivacy

    /** How remote images travel. The health check is built on the first tap on Test connection. */
    val imageRoute =
        ImageRouteState(behavior, services.host.relayTokens, { services.host.relayHealth.check(it) }, scope)

    /** The avatars of the user's own addresses; a change redraws the mail that shows them. */
    val ownAvatars =
        OwnAvatarsState(services.ownAvatars(behavior::avatarOptions), services.pickers.avatarPhotos, scope) {
            list.refreshAll()
        }

    val outOfOffice: OutOfOfficeState get() = services.outOfOffice

    val contributors: ContributorsState get() = services.contributors

    val accounts: AccountsState =
        AccountsState(
            services.accounts,
            scope,
            services.signIns,
            services.host.calendarLogins?.let(::LoginOfferedAccounts),
        ) {
            list.refreshAll()
            outOfOffice.refresh()
            contacts.reload()
            folders.reload()
            addressPins.reload()
        }

    /** Null where the platform has no instant pushes, which hides the Notifications page. */
    val notifications =
        services.instantPush?.let {
            NotificationSettingsState(it, scope, services.stores.alerts.previews) { accounts.accounts }
        }

    /** Null where the platform cannot open or save files, which hides both of its rows. */
    val settingsFile =
        services.settingsFileState(settingsParts(settings, behavior, folders, addressPins, notifications), folders) {
            accounts.accounts
        }

    val compose =
        ComposeStates(services, scope, behavior, accounts, ownAvatars, dates)

    val moveToasts: MoveToasts get() = services.moveToasts

    val requests: MailRequests get() = services.requests

    /** The Read view's services, folders, and privacy setting; its toasts join the move toasts. */
    val reading =
        ReadWiring(
            services,
            behavior,
            folders,
            edits,
            folderActions(folders.all, folders.colors, folders.rules) { knownAddresses(it) },
            codeEnds,
            // On the relay route pages show images from the prefetch's cache, by its states.
            ReadRelay(services.remoteImages.images, services.stores.images.cache),
        )

    /** The message's body without waiting for its inline images, which a reply does not quote. */
    suspend fun messageContent(message: MailMessage): MessageContent? =
        services.dates.foreground.during { services.bodies.content(message).first() }
}

/** Avatars load from outside the user's servers only while Website icons is on. */
internal fun MailBehaviorState.avatarOptions(): AvatarOptions =
    behavior.avatars.let { avatarOptions(it.websiteIcons, it.iconSource, it.bulwarkAddress) }
