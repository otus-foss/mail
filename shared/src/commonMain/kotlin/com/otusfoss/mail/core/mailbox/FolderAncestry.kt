package com.otusfoss.mail.core.mailbox

/**
 * What is above each of [folders]. It indexes the list once, so walking up from every folder of an
 * account shares one of these instead of indexing the whole list again per folder.
 */
class FolderAncestry(
    folders: List<MailFolder>,
) {
    private val byId = folders.associateBy { it.id }

    /** The folders above [folder], nearest first. A parent cycle ends the list. */
    fun above(folder: MailFolder): List<MailFolder> {
        val seen = mutableSetOf(folder.id)
        return buildList {
            var parent = folder.parentId?.let(byId::get)
            while (parent != null && seen.add(parent.id)) {
                add(parent)
                parent = parent.parentId?.let(byId::get)
            }
        }
    }

    /** [folder], then the folders above it, nearest first. */
    fun upFrom(folder: MailFolder): List<MailFolder> = listOf(folder) + above(folder)

    /** Whether [folder] is Trash or Spam, or below one of them, where mail is on its way out. */
    fun inBin(folder: MailFolder): Boolean = upFrom(folder).any { it.isBin }

    /**
     * The role [folder] counts as when mail is judged by where it is: Trash or Spam for one below
     * either, since its mail is discarded too, else its own [MailFolder.role].
     */
    fun countingRole(folder: MailFolder): MailboxRole? = upFrom(folder).firstOrNull { it.isBin }?.role ?: folder.role
}

/** These folders without Trash, Spam, and the folders below them. */
fun List<MailFolder>.outsideBins(): List<MailFolder> = filterNot(FolderAncestry(this)::inBin)
