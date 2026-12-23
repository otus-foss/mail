package com.otusfoss.mail.core.settings.domain

import com.otusfoss.mail.core.mailbox.MailboxRole

/**
 * A mailbox pinned to the sidebar's Pinned section. A pin whose folder no account has, such as
 * Read later while it is off, stays saved and shows once the folder exists.
 */
sealed interface SidebarPin {
    val storageValue: String

    /** Each account's inbox, with the other folders chosen for it. */
    data object Inbox : SidebarPin {
        override val storageValue = "inbox"
    }

    /** Each account's Read later folder. */
    data object ReadLater : SidebarPin {
        override val storageValue = "read_later"
    }

    /** Every thread where the user and someone else both wrote, from each account's inbox and Sent. */
    data object Conversations : SidebarPin {
        override val storageValue = "conversations"
    }

    /** The mail that waits to come back to the Inbox, from every folder. */
    data object Reminders : SidebarPin {
        override val storageValue = "reminders"
    }

    /** Every account's newsletters; not a mailbox, but it sits with them in the sidebar. */
    data object Subscriptions : SidebarPin {
        override val storageValue = "subscriptions"
    }

    /** Every login's contacts; not a mailbox, but it sits with them in the sidebar. */
    data object Contacts : SidebarPin {
        override val storageValue = "contacts"
    }

    /** The mail with a date still coming, from every folder. It shows while Find dates in mail is on. */
    data object Upcoming : SidebarPin {
        override val storageValue = "upcoming"
    }

    /** Each account's folder with [role], such as `sent` (RFC 8621, section 2). */
    data class Role(
        val role: MailboxRole,
    ) : SidebarPin {
        override val storageValue = "$ROLE_PREFIX${role.wire}"
    }

    /** One of the user's folders, merged across accounts; [key] is its lower-case path. */
    data class Folder(
        val key: List<String>,
    ) : SidebarPin {
        override val storageValue = FOLDER_PREFIX + key.joinToString(PATH_SEPARATOR) { it.escaped() }
    }

    /** The user's saved view with [id]; its name lives with the view. */
    data class View(
        val id: String,
    ) : SidebarPin {
        override val storageValue = "$VIEW_PREFIX$id"
    }

    companion object {
        /**
         * Inbox, Read later, Conversations, Reminders and Subscriptions, then the system folders in the
         * order the sidebar always listed them, Contacts, and Upcoming.
         */
        val defaults: List<SidebarPin> =
            listOf(Inbox, ReadLater, Conversations, Reminders, Subscriptions) +
                MailboxRole.combined.map(::Role) +
                Contacts +
                Upcoming

        /**
         * Pins added to [defaults] after layouts were saved. A layout saved before one of them pins it
         * once; after that the user's choice stays. The Inbox was always shown before it became a pin.
         */
        val introduced: List<SidebarPin> =
            listOf(Contacts, Inbox, Role(MailboxRole.Scheduled), Reminders, Subscriptions, Upcoming)

        /** [pins] saved as one value without commas or line breaks, so it fits one layout line. */
        fun encode(pins: List<SidebarPin>): String = pins.joinToString(SEPARATOR) { it.storageValue }

        /** Pins this version does not know are left out. */
        fun decode(saved: String): List<SidebarPin> =
            saved
                .split(SEPARATOR)
                .mapNotNull(::fromStorageValue)
                .distinct()

        /** Null for a value this version does not know. */
        fun fromStorageValue(value: String): SidebarPin? =
            when {
                value == Inbox.storageValue -> Inbox
                value == ReadLater.storageValue -> ReadLater
                value == Conversations.storageValue -> Conversations
                value == Reminders.storageValue -> Reminders
                value == Subscriptions.storageValue -> Subscriptions
                value == Contacts.storageValue -> Contacts
                value == Upcoming.storageValue -> Upcoming
                value.startsWith(ROLE_PREFIX) -> MailboxRole.of(value.removePrefix(ROLE_PREFIX))?.let(::Role)
                value.startsWith(FOLDER_PREFIX) -> folder(value.removePrefix(FOLDER_PREFIX))
                value.startsWith(VIEW_PREFIX) -> View(value.removePrefix(VIEW_PREFIX))
                else -> null
            }

        private fun folder(path: String): Folder? =
            path
                .split(PATH_SEPARATOR)
                .map { it.unescaped() }
                .takeIf { names -> names.none(String::isEmpty) }
                ?.let(::Folder)

        private const val SEPARATOR = ","
        private const val PATH_SEPARATOR = "/"
        private const val ROLE_PREFIX = "role:"
        private const val FOLDER_PREFIX = "folder:"
        private const val VIEW_PREFIX = "view:"
    }
}

// Folder names may hold any character, so the ones the stored value splits on are percent-encoded.
private val escapes = listOf("%" to "%25", "," to "%2C", "/" to "%2F", "\n" to "%0A", "\r" to "%0D")

private fun String.escaped(): String = escapes.fold(this) { text, (raw, code) -> text.replace(raw, code) }

private fun String.unescaped(): String =
    escapes.reversed().fold(this) { text, (raw, code) -> text.replace(code, raw, ignoreCase = true) }
