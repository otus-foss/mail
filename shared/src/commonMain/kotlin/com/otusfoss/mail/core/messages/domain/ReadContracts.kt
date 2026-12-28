package com.otusfoss.mail.core.messages.domain

import com.otusfoss.mail.core.mailbox.FolderAncestry
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole

/** A file attached to a message, as the Read view lists it. [size] is in bytes. */
data class MailAttachment(
    val name: String,
    val type: String,
    val size: Long,
    val blobId: String,
)

/**
 * How to leave the mailing list a message came from, read from its `List-Unsubscribe` header
 * (RFC 2369). [web] is an address to open, [mail] a mailto address. [oneClick] says [web] also
 * takes the one-click POST of RFC 8058, which leaves the list without opening the page.
 * [listId] is the id inside the `List-Id` header (RFC 2919), such as `weekly.example.org`.
 * [deliveredTo] holds the addresses the mail was delivered to, from `Delivered-To` and
 * `X-Original-To`, which a mailto request should come from when the list wrote to a Bcc.
 * [site] is the registrable domain of the address that takes the request, web before mail, which
 * tells apart two mails that name the same [listId].
 */
data class Unsubscribe(
    val web: String? = null,
    val mail: String? = null,
    val deliveredTo: List<String> = emptyList(),
    val listId: String? = null,
    val oneClick: Boolean = false,
    val site: String? = null,
) {
    /** Whether the app can ask the list itself, by mail or by POST, before it opens [web]. */
    val takesRequest: Boolean get() = mail != null || oneClick
}

/**
 * A mailbox a message can be in, as the Read view names it: [path] runs from the top folder to this
 * one. [role] is null for the user's own folders. [color] is the saved folder color's name.
 * [readLater] marks the Read later folder, which the bookmark shows instead. [countsAs] is the role
 * that decides whether the mail's dates count, which a folder below Trash or Spam takes from it.
 */
data class MessageFolder(
    val id: String,
    val path: List<String>,
    val role: MailboxRole? = null,
    val color: String? = null,
    val readLater: Boolean = false,
    val countsAs: MailboxRole? = role,
) {
    val name: String get() = path.last()
    val system: Boolean get() = role != null
}

/** These folders by id, each under its own name alone, for judging mail by where it is. */
fun List<MailFolder>.messageFoldersById(): Map<String, MessageFolder> {
    val ancestry = FolderAncestry(this)
    return associate {
        it.id to MessageFolder(it.id, listOf(it.mailboxName), it.role, countsAs = ancestry.countingRole(it))
    }
}

/** When remote images in a message load. See Settings › Privacy & security. */
enum class RemoteImages { Always, Known, Never }

/**
 * A mailing list a message came from. [name] is the list or sender name, and [olderIds]
 * are the server ids of the list's older mails in the account.
 */
data class MailingList(
    val name: String,
    val olderIds: List<String>,
)

/** Blocks senders with a server-side rule that files their mail as spam. */
fun interface SenderBlocks {
    suspend fun block(message: MailMessage): BlockOutcome
}

/** What blocking a sender did. */
enum class BlockOutcome {
    Blocked,

    /** The address cannot go into a rule as it is shown, so nothing was saved. */
    UnusableAddress,

    /** The account's rules were edited in another app; blocking would replace them, so nothing was saved. */
    EditedElsewhere,

    /** The account runs no rules or has no Junk folder, or the server refused. */
    Failed,
}
