package com.otusfoss.mail.core.messages.domain

import com.otusfoss.mail.core.mailbox.MailboxRole

/**
 * A mailbox of [account], or of every account when null. A [role] finds the folder with that role,
 * whatever it is named; without one, [name] finds the user's folders of that name.
 */
data class MailboxScope(
    val account: String?,
    val name: String,
    val role: MailboxRole? = null,
) {
    fun matches(location: MailLocation): Boolean =
        holds(location.mailbox, location.mailboxRole) && (account == null || location.accountId == account)

    /** Whether a mailbox named [mailbox] with [mailboxRole] is this one. */
    fun holds(
        mailbox: String,
        mailboxRole: MailboxRole?,
    ): Boolean = if (role != null) mailboxRole == role else mailboxRole == null && mailbox == name

    companion object {
        /** Every account's inbox, the default search scope. */
        val Inbox = MailboxScope(null, MailboxRole.Inbox.title, MailboxRole.Inbox)
    }
}

/**
 * Which messages to load: all or named mailboxes of every account, one folder of one account, or
 * several such folders.
 */
sealed interface MailScope {
    /** Every account's folder with [role]; its messages are filed under the role's title. */
    data class Role(
        val role: MailboxRole,
    ) : MailScope

    /**
     * Every account's folders of several roles, such as the inbox with Spam and Trash. Their
     * messages are filed under each role's title.
     */
    data class Roles(
        val roles: List<MailboxRole>,
        /** Also every account's own folders, which have no role, under their own names. */
        val ownFolders: Boolean = false,
    ) : MailScope

    /** Every mailbox of every account except Spam and Trash (and folders nested under them). */
    data object AllMail : MailScope

    data object AllMailboxes : MailScope

    /**
     * The Upcoming page: every conversation whose date is today or later, from whatever folder it is
     * in. The device finds them by their dates, so it names no mailbox.
     */
    data object Upcoming : MailScope

    /** The Reminders page: its mail is wherever the user left it, so it names no mailbox either. */
    data object Reminders : MailScope

    /**
     * The chosen mailboxes of [accounts]. Empty choices load every mailbox or account; without
     * [includeBins], an empty mailbox choice leaves out Spam and Trash (and folders under them).
     */
    data class Mailboxes(
        val mailboxes: Set<MailboxScope>,
        val accounts: Set<String> = emptySet(),
        val includeBins: Boolean = false,
    ) : MailScope

    /** [accountId] is the login; [folderId] is the server's mailbox id. */
    data class Folder(
        val accountId: String,
        val folderId: String,
    ) : MailScope

    /** Folders of one or more accounts, such as each account's Read later folder. */
    data class Folders(
        val folders: Set<Folder>,
    ) : MailScope

    /**
     * Whether mail filed away stays on this list: Upcoming is not a folder, so only Trash, Spam, and
     * deleting take a row off it.
     */
    val keepsFiled: Boolean get() = this == Upcoming

    companion object {
        /** Every account's inbox. */
        val Inbox: MailScope = Role(MailboxRole.Inbox)
    }
}
