package com.otusfoss.mail.app

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.feature.contacts.domain.CardKey

/** Every page, including subpages. Pages without a parent are sidebar destinations. */
internal sealed interface MailPage {
    /** Where the chevron and the system back gesture lead; null for sidebar destinations. */
    val parent: MailPage?
        get() = null

    /** The sidebar destination this page belongs to. */
    val root: MailPage
        get() = parent?.root ?: this

    /** How many parents lead back to a sidebar destination, which is at depth 0. */
    val depth: Int
        get() = parent?.let { it.depth + 1 } ?: 0

    /** A page without arguments, which saves as its name. */
    sealed interface Fixed : MailPage

    /** A list page with a sidebar pin of its own, which holds mail from every folder. */
    sealed interface Pinned : Fixed

    /** A page of Settings, which the settings routing draws. */
    sealed interface SettingsPage : MailPage

    /** A page under Writing in Mail behavior, which the writing routing draws. */
    sealed interface WritingPage : MailPage

    /** A page at the end of Settings about Mail itself, which the about routing draws. */
    sealed interface AboutPage : MailPage

    /** A list of the mail in some folders, which the folder routing draws. */
    sealed interface FolderMail : MailPage

    data object Inbox : Fixed

    data object Settings : Fixed, SettingsPage

    data object EmailAccounts : Fixed, SettingsPage {
        override val parent = Settings
    }

    data object Appearance : Fixed, SettingsPage {
        override val parent = Settings
    }

    data object Notifications : Fixed, SettingsPage {
        override val parent = Settings
    }

    data object NotificationOverrides : Fixed, SettingsPage {
        override val parent = Notifications
    }

    data object Behavior : Fixed, SettingsPage {
        override val parent = Settings
    }

    data object SidebarSettings : Fixed, SettingsPage {
        override val parent = Behavior
    }

    data object FilterPanelSettings : Fixed, SettingsPage {
        override val parent = Behavior
    }

    data object PinnedSettings : Fixed, SettingsPage {
        override val parent = SidebarSettings
    }

    data object ThemeSettings : Fixed, SettingsPage {
        override val parent = Appearance
    }

    data object MailListSettings : Fixed, SettingsPage {
        override val parent = Appearance
    }

    data object ActionBarSettings : Fixed, SettingsPage {
        override val parent = Behavior
    }

    data object Storage : Fixed, SettingsPage {
        override val parent = Behavior
    }

    data object Privacy : Fixed {
        override val parent = Settings
    }

    data object AllowedSenders : Fixed {
        override val parent = Privacy
    }

    /** A draft started from [request]; it closes back to [parent], the page that opened it. */
    data class Compose(
        val request: ComposeRequest,
        override val parent: MailPage = Inbox,
    ) : MailPage

    data object Folders : Fixed, SettingsPage {
        override val parent = Settings
    }

    data object Rules : Fixed, SettingsPage {
        override val parent = Folders
    }

    data object License : Fixed, AboutPage {
        override val parent = Settings
    }

    data object OtherSoftware : Fixed, AboutPage {
        override val parent = License
    }

    /** The license of the software called [name], one of those Mail contains. */
    data class SoftwareLicense(
        val name: String,
    ) : AboutPage {
        override val parent = OtherSoftware
    }

    data object Signatures : Fixed, WritingPage {
        override val parent = Behavior
    }

    /** Edits the signature of the identity [identityId] of [accountId]. */
    data class SignatureEditor(
        val accountId: String,
        val identityId: String,
    ) : WritingPage {
        override val parent = Signatures
    }

    data object Templates : Fixed, WritingPage {
        override val parent = Behavior
    }

    /** Edits the template [templateId], or a new one while none has that id. */
    data class TemplateEditor(
        val templateId: String,
    ) : WritingPage {
        override val parent = Templates
    }

    /** The accounts' automatic replies, or an only account's reply itself. */
    data object OutOfOffice : Fixed {
        override val parent = Behavior
    }

    /** Edits the automatic reply of the login [accountId], one of several. */
    data class OutOfOfficeReply(
        val accountId: String,
    ) : MailPage {
        override val parent = OutOfOffice
    }

    /**
     * One folder's settings from Settings › Folders & rules: [accountId] is the login, [folderId]
     * the mailbox id, and [sharedIn] the JMAP account of a mailbox shared with the login, else null.
     */
    data class FolderDetail(
        val accountId: String,
        val folderId: String,
        val sharedIn: String? = null,
    ) : SettingsPage {
        override val parent = Folders
    }

    /** One folder's messages; [accountId] is the login and [folderId] the server's mailbox id. */
    data class Folder(
        val accountId: String,
        val folderId: String,
    ) : FolderMail

    /** One system folder of every account, such as the Trash of all of them. */
    data class Combined(
        val role: MailboxRole,
    ) : FolderMail

    /** Every account's Read later folder. */
    data object ReadLater : Pinned

    /** Every thread where the user and someone else both wrote, across accounts. */
    data object Conversations : Pinned

    /** The mail that waits to come back to the Inbox. */
    data object Reminders : Pinned

    /** Every conversation with a date still coming; see docs/dates.md. */
    data object Upcoming : Pinned

    /** One of the user's folders, merged across accounts; [key] is its lower-case path. */
    data class Shared(
        val key: List<String>,
    ) : FolderMail

    /** The saved view with [id]. */
    data class View(
        val id: String,
    ) : MailPage

    /** The editor of the saved view with [id]. */
    data class ViewEditor(
        val id: String,
    ) : MailPage {
        override val parent = View(id)
    }

    /** Every account's newsletters. */
    data object Subscriptions : Fixed

    /** One newsletter's mail: what [addresses] sent to [accountId], under its [name]. */
    data class SubscriptionMail(
        val accountId: String,
        val name: String,
        val addresses: List<String>,
    ) : MailPage {
        override val parent = Subscriptions
    }

    /** Every login's contacts. */
    data object Contacts : Fixed

    /**
     * One person, opened from the card [key]; a group card opens its members. Opened from a mail, it
     * leads back to [parent], the page that mail is on.
     */
    data class Contact(
        val key: CardKey,
        override val parent: MailPage = Contacts,
    ) : MailPage

    /** The editor for the card [key], or for a new contact while it is null; it closes back to [parent]. */
    data class ContactEditor(
        val key: CardKey? = null,
        override val parent: MailPage = key?.let { Contact(it) } ?: Contacts,
    ) : MailPage

    /** All mail from [address], under the person's [name], opened from a mail on [parent]. */
    data class PersonMail(
        val name: String,
        val address: String,
        override val parent: MailPage,
    ) : MailPage

    companion object {
        /**
         * Every page without arguments; MailPageSaverTest checks it against the `Fixed` objects.
         * Lazy, because the first page object to load also loads this interface, and an eager list
         * would then hold null for that page.
         */
        val fixed: List<Fixed> by lazy {
            listOf(
                Inbox,
                Settings,
                EmailAccounts,
                Appearance,
                Notifications,
                NotificationOverrides,
                Behavior,
                SidebarSettings,
                FilterPanelSettings,
                PinnedSettings,
                ThemeSettings,
                MailListSettings,
                ActionBarSettings,
                Storage,
                Privacy,
                AllowedSenders,
                Folders,
                Rules,
                License,
                OtherSoftware,
                Signatures,
                Templates,
                OutOfOffice,
                ReadLater,
                Conversations,
                Reminders,
                Subscriptions,
                Upcoming,
                Contacts,
            )
        }
    }
}
