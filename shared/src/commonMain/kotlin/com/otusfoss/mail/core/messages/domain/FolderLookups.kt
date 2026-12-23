package com.otusfoss.mail.core.messages.domain

import com.otusfoss.mail.core.mailbox.MailboxRole

/** Every folder of [mailboxIds] that [folders] knows, the inbox first and then the rest by path. */
fun orderedFolders(
    mailboxIds: Set<String>,
    folders: Map<String, MessageFolder>,
): List<MessageFolder> =
    mailboxIds
        .mapNotNull(folders::get)
        .sortedWith(compareBy<MessageFolder> { it.role != MailboxRole.Inbox }.thenBy { it.sortKey })

/** Whether one of [mailboxIds] is the Spam folder, where remote images and unsubscribing stay off. */
fun inJunk(
    mailboxIds: Set<String>,
    folders: Map<String, MessageFolder>,
): Boolean = mailboxIds.any { folders[it]?.role == MailboxRole.Junk }

private val MessageFolder.sortKey: String
    get() = path.joinToString("/") { it.lowercase() }
