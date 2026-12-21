package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.anyOf
import com.otusfoss.core.jmap.getFound
import com.otusfoss.core.jmap.isTemporary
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
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.PossibleReply
import com.otusfoss.mail.core.messages.domain.ReplyFinding
import com.otusfoss.mail.core.messages.domain.ReplyLookup
import com.otusfoss.mail.core.messages.domain.ReplyReminder
import com.otusfoss.mail.core.messages.domain.isAnsweredBy

/**
 * Looks for a reply in the sent mail's thread (RFC 8621, section 3). When that has none, it searches
 * for messages whose `In-Reply-To` or `References` header names the mail, which a server may keep in
 * another thread, as after a changed subject. [own] gives the user's addresses.
 */
class JmapReplyLookup(
    private val connections: JmapConnections,
    private val own: () -> OwnAddresses,
) : ReplyLookup {
    override suspend fun find(reminder: ReplyReminder): ReplyFinding =
        jmapCallOr(ReplyFinding.Unknown) {
            val account = connections.mailAccount(reminder.accountId) ?: return ReplyFinding.Unknown
            val thread = account.threadEmails(reminder.emailId, PROPERTIES)
            val mail = thread.firstOrNull { it.id == reminder.emailId }
            when {
                mail == null || mail.isDraft -> ReplyFinding.Gone
                reminder.isAnsweredByAny(thread, inThread = true) -> ReplyFinding.Replied
                reminder.isAnsweredByAny(account.naming(reminder), inThread = false) -> ReplyFinding.Replied
                else -> ReplyFinding.NoReply
            }
        }

    private fun ReplyReminder.isAnsweredByAny(
        emails: List<EmailObject>,
        inThread: Boolean,
    ): Boolean = jmapDecoding { emails.any { !it.isDraft && isAnsweredBy(it.possibleReply(inThread), own()) } }

    /**
     * The emails with a header that contains [reminder]'s Message-ID. None on a server that cannot
     * search headers, where the thread alone has to tell.
     */
    private suspend fun MailAccount.naming(reminder: ReplyReminder): List<EmailObject> {
        val messageId = reminder.messageId ?: return emptyList()
        val filter = anyOf(headerFilter("In-Reply-To", messageId), headerFilter("References", messageId))
        return try {
            connection
                .request {
                    val query = call(QueryMethod(EmailType, id, filter))
                    getFound(query, EmailType, PROPERTIES)
                }.list
        } catch (error: JmapException.MethodError) {
            if (error.isTemporary) throw error
            emptyList()
        }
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
