package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.isMuted
import com.otusfoss.mail.core.mail.objects
import com.otusfoss.mail.core.mail.withMailAccount
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.isDeviceDraftId

/**
 * Which emails a mute of a conversation marks, and whether it is muted. Muting sets the keyword
 * on every email of the thread, read from the server, since the row lists only the emails in its
 * folder; offline the row's own emails stand in.
 */
internal class ConversationMuting(
    private val connections: JmapConnections,
    private val cache: MailCache,
) {
    suspend fun isMuted(message: MailMessage): Boolean =
        fromServer(message) { it.threadEmails(message.emailId, PROPERTIES) }?.any { it.isMuted }
            ?: cachedMuted(message)

    /** The thread's Email ids, or the row's own emails when the server cannot be read. */
    suspend fun emailIds(message: MailMessage): List<String> =
        fromServer(message) { it.threadEmailIds(message.emailId) } ?: message.memberIds

    /** What [read] gives of the thread; null when the server could not be read or knows no such thread. */
    private suspend fun <T> fromServer(
        message: MailMessage,
        read: suspend (MailAccount) -> List<T>,
    ): List<T>? {
        if (message.emailId.isEmpty() || isDeviceDraftId(message.emailId)) return null
        return connections.withMailAccount(message.location.accountId) { read(it) }?.ifEmpty { null }
    }

    /** Offline, the list's copies of the row's emails answer. */
    private suspend fun cachedMuted(message: MailMessage): Boolean =
        listOf(CacheKind.Email, CacheKind.Member).any { kind ->
            cache
                .objects(message.location.accountId, kind, EmailObject.serializer(), message.memberIds)
                .values
                .any { it.isMuted }
        }

    private companion object {
        val PROPERTIES = listOf("id", "receivedAt", "keywords")
    }
}
