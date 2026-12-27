package com.otusfoss.mail.core.reminders.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.QueryResult
import com.otusfoss.core.jmap.anyOf
import com.otusfoss.core.jmap.getFound
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.core.jmap.jmapDecoding
import com.otusfoss.mail.core.mail.AUTO_SUBMITTED_PROPERTY
import com.otusfoss.mail.core.mail.CONTENT_TYPE_PROPERTY
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.RETURN_PATH_PROPERTY
import com.otusfoss.mail.core.mail.headerFilter
import com.otusfoss.mail.core.mail.isAutomatic
import com.otusfoss.mail.core.mail.isDraft
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.receivedTime
import com.otusfoss.mail.core.mail.unlessRefused
import com.otusfoss.mail.core.messages.data.threadEmails
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.reminders.domain.PossibleReply
import com.otusfoss.mail.core.reminders.domain.ReminderReason
import com.otusfoss.mail.core.reminders.domain.ReplyFinding
import com.otusfoss.mail.core.reminders.domain.ReplyLookup
import com.otusfoss.mail.core.reminders.domain.mayBeAnsweredBy
import com.otusfoss.mail.core.remoteimages.domain.MessageKey

/**
 * Looks for a reply in the sent mail's thread (RFC 8621, section 3). When that has none, it searches
 * for messages whose `In-Reply-To` or `References` header names the mail, which a server may keep in
 * another thread, as after a changed subject. [own] gives the user's addresses for a mail of a
 * login, or null when they could not be read, since the user's own mail must not count as a reply.
 * It is asked only once some message could be one.
 */
class JmapReplyLookup(
    private val connections: JmapConnections,
    private val own: suspend (loginId: String) -> OwnAddresses?,
) : ReplyLookup {
    override suspend fun find(
        mail: MessageKey,
        reason: ReminderReason.NoReply,
    ): ReplyFinding =
        jmapCallOr(ReplyFinding.Unknown) {
            val account = connections.mailAccount(mail.loginId) ?: return ReplyFinding.Unknown
            val thread = account.threadEmails(mail.emailId, PROPERTIES)
            val sent = thread.firstOrNull { it.id == mail.emailId }
            if (sent == null || sent.isDraft) return ReplyFinding.Gone
            val inThread = found(mail, reason, thread, inThread = true)
            if (inThread != ReplyFinding.NoReply) return inThread
            found(mail, reason, account.naming(reason.messageId), inThread = false)
        }

    /** Whether one of [emails], other than [mail] itself, is a reply that the user did not write. */
    private suspend fun found(
        mail: MessageKey,
        reason: ReminderReason.NoReply,
        emails: List<EmailObject>,
        inThread: Boolean,
    ): ReplyFinding {
        val replies =
            jmapDecoding {
                emails.filterNot { it.isDraft || it.id == mail.emailId }.map { it.possibleReply(inThread) }
            }.filter(reason::mayBeAnsweredBy)
        if (replies.isEmpty()) return ReplyFinding.NoReply
        val mine = own(mail.loginId)
        return when {
            mine == null -> ReplyFinding.Unknown
            replies.all { mine.isMineAnywhere(it.sender) } -> ReplyFinding.NoReply
            else -> ReplyFinding.Replied
        }
    }

    /**
     * The emails with a header that contains [messageId]. None on a server that cannot
     * search headers, where the thread alone has to tell. A server that refuses one `/get` of all
     * it found, for more ids than `maxObjectsInGet`, is asked for them in batches.
     */
    private suspend fun MailAccount.naming(messageId: String?): List<EmailObject> {
        if (messageId == null) return emptyList()
        val filter = anyOf(headerFilter("In-Reply-To", messageId), headerFilter("References", messageId))
        lateinit var query: JmapCall<QueryResult>
        lateinit var found: JmapCall<GetResult<EmailObject>>
        val response =
            connection.send {
                query = call(QueryMethod(EmailType, id, filter))
                found = getFound(query, EmailType, PROPERTIES)
            }
        // The query's own error says why; the lookup that depends on it would only fail its reference.
        val ids =
            try {
                response[query].ids
            } catch (error: JmapException.MethodError) {
                if (error.type != "unsupportedFilter") throw error
                // The get then fails too, and there is nothing to ask for in batches.
                emptyList()
            }
        return unlessRefused { response[found].list }
            ?: ids
                .chunked(session.getBatch)
                .flatMap { connection.call(GetMethod(EmailType, id, JmapIds.Of(it), PROPERTIES)).list }
    }

    private companion object {
        val PROPERTIES =
            listOf(
                "id",
                "from",
                "receivedAt",
                "keywords",
                "inReplyTo",
                "references",
                AUTO_SUBMITTED_PROPERTY,
                CONTENT_TYPE_PROPERTY,
                RETURN_PATH_PROPERTY,
            )
    }
}

private fun EmailObject.possibleReply(inThread: Boolean) =
    PossibleReply(
        sender = from?.firstOrNull()?.email.orEmpty(),
        receivedAt = receivedTime,
        inThread = inThread,
        answers = inReplyTo.orEmpty() + references.orEmpty(),
        automatic = isAutomatic,
    )
