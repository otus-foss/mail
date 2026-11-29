package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.MailFolder

/** How many folders sit directly inside [folder]. */
fun AccountFolders.subfolderCount(folder: MailFolder): Int = folders.count { it.parentId == folder.id }

/** Only an empty folder can be deleted; servers refuse the others (RFC 8621, section 2.5). */
fun MailFolder.deletable(subfolders: Int): Boolean = isCustom && rights.mayDelete && total == 0L && subfolders == 0
