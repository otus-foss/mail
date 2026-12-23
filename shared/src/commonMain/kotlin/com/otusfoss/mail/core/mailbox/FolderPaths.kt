package com.otusfoss.mail.core.mailbox

/** The names from the top level down to the user's own folder [mailboxId]; null when there is no such folder. */
fun AccountFolders.ownFolderPath(mailboxId: String): List<String>? =
    folder(mailboxId)?.takeIf { it.isCustom }?.let(::pathTo)

/** The user's own folder at [path], ignoring case; null when there is none. */
fun AccountFolders.ownFolderAt(path: List<String>): MailFolder? {
    val key = path.map(String::lowercase)
    return folders.firstOrNull { folder -> folder.isCustom && pathTo(folder).map(String::lowercase) == key }
}

private fun AccountFolders.pathTo(folder: MailFolder): List<String> =
    ancestors(folders, folder).reversed().plus(folder).map { it.mailboxName }
