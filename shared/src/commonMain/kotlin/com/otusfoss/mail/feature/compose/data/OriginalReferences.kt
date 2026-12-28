package com.otusfoss.mail.feature.compose.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.objects
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.OriginalEmail
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The References of the messages that replies answer, for drafts that started without them. They
 * come from the body in [cache], which an opened message has, also after the server deleted it, and
 * else from the server. They never change, so each is asked for once while the app runs.
 */
internal class OriginalReferences(
    private val connections: JmapConnections,
    private val cache: MailCache,
) {
    private val lock = Mutex()
    private val read = mutableMapOf<OriginalEmail, List<String>>()

    /**
     * [draft] with every reference of the message it answers. Fails when the server does not answer,
     * so no copy is stored that would lose them. An original in another account must not hold the
     * draft back, and one that is gone or whose id now stands for another message has none to give.
     */
    suspend fun complete(draft: Draft): Draft {
        val original = draft.unreadReferences ?: return draft
        val known = lock.withLock { read[original] } ?: find(original, draft)
        return draft.copy(references = (known.orEmpty() + draft.references).distinct(), unreadReferences = null)
    }

    private suspend fun find(
        original: OriginalEmail,
        draft: Draft,
    ): List<String>? {
        val email =
            kept(original)?.takeIf { it.references != null && it.messageId == draft.inReplyTo }
                ?: if (original.loginId == draft.accountId) asked(original) else jmapCallOr(null) { asked(original) }
        if (email == null || email.messageId.orEmpty() != draft.inReplyTo) return null
        val references = email.references.orEmpty()
        lock.withLock { read[original] = references }
        return references
    }

    private suspend fun kept(original: OriginalEmail): EmailObject? =
        try {
            cache.objects(
                original.loginId,
                CacheKind.Body,
                EmailObject.serializer(),
                listOf(original.emailId),
            )[original.emailId]
        } catch (expected: CacheStorageException) {
            null
        }

    private suspend fun asked(original: OriginalEmail): EmailObject? {
        val account = connections.mailAccount(original.loginId) ?: return null
        val get = GetMethod(EmailType, account.id, JmapIds.Of(listOf(original.emailId)), PROPERTIES)
        return account.connection
            .call(get)
            .list
            .firstOrNull()
    }

    private companion object {
        /** Every Email decodes with `receivedAt`. */
        val PROPERTIES = listOf("id", "messageId", "references", "receivedAt")
    }
}
