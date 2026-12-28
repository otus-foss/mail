package com.otusfoss.mail.core.reminders.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.JmapResponse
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
import com.otusfoss.mail.core.mail.withMailAccount
import com.otusfoss.mail.core.messages.data.CallGroup
import com.otusfoss.mail.core.messages.data.sendAll
import com.otusfoss.mail.core.messages.data.threadEmails
import com.otusfoss.mail.core.messages.data.threadGroup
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
 *
 * [findAll] asks about many mails in one request and keeps only the answers that are certain. What
 * the shared request leaves open, or cannot tell because it failed, it asks with [find].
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

    override suspend fun findAll(
        loginId: String,
        waiting: Map<MessageKey, ReminderReason.NoReply>,
    ): Map<MessageKey, ReplyFinding> {
        val certain =
            connections
                .withMailAccount(loginId) { account ->
                    waiting.entries
                        .chunked(account.session.getBatch)
                        .flatMap { asked -> jmapCallOr(emptyList()) { certainOf(account, asked) } }
                        .toMap()
                }.orEmpty()
        return certain + super.findAll(loginId, waiting - certain.keys)
    }

    /** What one request tells for certain of the [asked] mails of [account]. */
    private suspend fun certainOf(
        account: MailAccount,
        asked: List<Map.Entry<MessageKey, ReminderReason.NoReply>>,
    ): List<Pair<MessageKey, ReplyFinding>> {
        val sentIds = asked.map { (mail, _) -> mail.emailId }
        val messageIds = asked.mapNotNull { (_, reason) -> reason.messageId }
        val threadCalls = account.threadGroup(sentIds, THREAD_PROPERTIES)
        val answers = account.connection.sendAll(listOf(threadCalls, account.namingGroup(messageIds)))
        val emails = answers.first() ?: account.threadEmails(sentIds, THREAD_PROPERTIES)
        val named = answers.last()
        val byId = emails.associateBy { it.id }
        val threads = emails.groupBy { it.threadId }
        val replies =
            asked.associate { (mail, reason) ->
                val thread = threads[byId[mail.emailId]?.threadId].orEmpty()
                val inThread = repliesAmong(thread, mail, reason, inThread = true)
                mail to inThread + repliesAmong(named.orEmpty(), mail, reason, inThread = false)
            }
        val mine = if (replies.values.any { it.isNotEmpty() }) own(account.login.id) else null
        return asked.mapNotNull { (mail, _) ->
            // A mail that the answer lacks may only be missing from it, so [find] confirms that it is gone.
            val sent = byId[mail.emailId] ?: return@mapNotNull null
            val finding = if (sent.isDraft) ReplyFinding.Gone else judged(replies.getValue(mail), mine)
            (mail to finding).takeUnless { finding == ReplyFinding.NoReply && named == null }
        }
    }

    /** Whether one of [emails], other than [mail] itself, is a reply that the user did not write. */
    private suspend fun found(
        mail: MessageKey,
        reason: ReminderReason.NoReply,
        emails: List<EmailObject>,
        inThread: Boolean,
    ): ReplyFinding {
        val replies = repliesAmong(emails, mail, reason, inThread)
        return judged(replies, mine = if (replies.isEmpty()) null else own(mail.loginId))
    }

    /** Those of [emails], other than [mail] itself, that answer it unless the user wrote them. */
    private fun repliesAmong(
        emails: List<EmailObject>,
        mail: MessageKey,
        reason: ReminderReason.NoReply,
        inThread: Boolean,
    ): List<PossibleReply> =
        jmapDecoding {
            emails.filterNot { it.isDraft || it.id == mail.emailId }.map { it.possibleReply(inThread) }
        }.filter(reason::mayBeAnsweredBy)

    /** What [replies] mean when [mine] are the user's addresses, or null when nobody could read them. */
    private fun judged(
        replies: List<PossibleReply>,
        mine: OwnAddresses?,
    ): ReplyFinding =
        when {
            replies.isEmpty() -> ReplyFinding.NoReply
            mine == null -> ReplyFinding.Unknown
            replies.all { mine.isMineAnywhere(it.sender) } -> ReplyFinding.NoReply
            else -> ReplyFinding.Replied
        }

    /**
     * The emails with a header that contains [messageId]. None on a server that cannot
     * search headers, where the thread alone has to tell. A server that refuses one `/get` of all
     * it found, for more ids than `maxObjectsInGet`, is asked for them in batches.
     */
    private suspend fun MailAccount.naming(messageId: String?): List<EmailObject> {
        if (messageId == null) return emptyList()
        lateinit var query: JmapCall<QueryResult>
        lateinit var found: JmapCall<GetResult<EmailObject>>
        val response =
            connection.send {
                query = call(QueryMethod(EmailType, id, naming(listOf(messageId))))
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

    /**
     * The emails with a header that contains one of [messageIds]. Null when the server refuses the
     * search or does not return every match, so one mail's replies may hide another's.
     */
    private fun MailAccount.namingGroup(messageIds: List<String>): CallGroup<List<EmailObject>?> {
        if (messageIds.isEmpty()) return CallGroup(size = 0) { { emptyList() } }
        return CallGroup(size = 2) {
            val query = call(QueryMethod(EmailType, id, naming(messageIds)))
            val found = getFound(query, EmailType, PROPERTIES)
            return@CallGroup { response: JmapResponse ->
                unlessRefused {
                    val matches = response[query]
                    val cutShort = matches.limit?.let { matches.ids.size >= it } == true
                    response[found].list.takeUnless { cutShort || it.size < matches.ids.size }
                }
            }
        }
    }

    private fun naming(messageIds: List<String>): JmapFilter =
        anyOf(messageIds.flatMap { listOf(headerFilter("In-Reply-To", it), headerFilter("References", it)) })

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

        val THREAD_PROPERTIES = PROPERTIES + "threadId"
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
