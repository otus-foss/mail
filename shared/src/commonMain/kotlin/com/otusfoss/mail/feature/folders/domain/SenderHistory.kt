package com.otusfoss.mail.feature.folders.domain

import com.otusfoss.mail.core.messages.domain.MailMessage

/** Where a sender's earlier mail was filed, read from the server rather than stored by the app. */
interface SenderHistory {
    /**
     * The folders of each recent message from the sender of [message] in its account, newest
     * first. Empty when the message is not on a server or the server cannot be read.
     */
    suspend fun recentFolders(message: MailMessage): List<Set<String>>
}

/**
 * The folder of [eligible] where the messages of [history] usually go: it holds the most of them, at
 * least [HABIT_MESSAGES], and at least half of those filed. A message only in [current], the folder
 * the user is filing from, is not filed yet and does not count. A tie goes to the folder of the
 * newer message.
 */
fun suggestedFolder(
    history: List<Set<String>>,
    eligible: Set<String>,
    current: String,
): String? {
    val filed = history.map { it - current }.filter { it.isNotEmpty() }
    return filed
        .flatMap { folders -> folders.filter { it in eligible } }
        .groupingBy { it }
        .eachCount()
        .maxByOrNull { it.value }
        ?.takeIf { it.value >= HABIT_MESSAGES && it.value * 2 >= filed.size }
        ?.key
}

/** How many messages in one folder make a habit; a single one can be a mistake or an exception. */
private const val HABIT_MESSAGES = 2
