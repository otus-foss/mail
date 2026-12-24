package com.otusfoss.mail.core.mail

import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapType
import kotlinx.serialization.Serializable

/** Only the mailboxes of each Email, for callers that need nothing else. */
val EmailFoldersType: JmapType<EmailFolders> = JmapType("Email", JmapCapability.MAIL, EmailFolders.serializer())

/** The Email properties [EmailFolders] reads. */
val EMAIL_FOLDERS_PROPERTIES = listOf("id", "mailboxIds")

/** The mailboxes an Email is in, without its other properties. */
@Serializable
data class EmailFolders(
    val id: String,
    val mailboxIds: Map<String, Boolean> = emptyMap(),
)
