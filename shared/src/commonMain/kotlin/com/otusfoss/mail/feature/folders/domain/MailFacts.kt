package com.otusfoss.mail.feature.folders.domain

/** What the device knows of one message when its phone rules run. */
data class MailFacts(
    val mailboxIds: Set<String>,
    val from: List<String>,
    val to: List<String>,
    val cc: List<String>,
    val subject: String,
    val listId: String?,
    /** Its keywords, which hold the markers the server adds for rules the phone cannot check itself. */
    val keywords: Set<String> = emptySet(),
)
