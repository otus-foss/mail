package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.JmapRequestBuilder
import com.otusfoss.core.jmap.JmapResponse
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailThreadType
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.ThreadObject
import com.otusfoss.mail.core.mail.ThreadType
import com.otusfoss.mail.core.mail.unlessRefused

/**
 * Every Email in the thread of [emailId] with [properties]. One request chains `Email/get` for its
 * `threadId`, `Thread/get` for the thread's Emails, and `Email/get` of those (RFC 8621, sections 3
 * and 4.2). When the server refuses the last call, for example because the thread holds more Emails
 * than one `/get` may return (`requestTooLarge`, RFC 8620, section 5.1), they follow in calls of at
 * most `maxObjectsInGet` ids. The server lists them oldest first.
 */
internal suspend fun MailAccount.threadEmails(
    emailId: String,
    properties: List<String>,
): List<EmailObject> = threadWith(emailId, properties, others = emptyList()).emails

/** The emails [ids], to read with [properties]. */
internal class EmailsToRead(
    val ids: Collection<String>,
    val properties: List<String>,
)

/** [threadEmails] for the threads of [emailIds], at most `maxObjectsInGet` of them. */
internal suspend fun MailAccount.threadEmails(
    emailIds: List<String>,
    properties: List<String>,
): List<EmailObject> {
    val threads = connection.sendAll(listOf(threadPart(emailIds, properties))).single()
    return threads.emails ?: emails(threads.unread, properties)
}

/** The one request of [threadEmails], to send among others; null when the server refuses its emails. */
internal fun MailAccount.threadGroup(
    emailIds: List<String>,
    properties: List<String>,
): CallGroup<List<EmailObject>?> {
    val group = threadPart(emailIds, properties)
    return CallGroup(group.size) {
        val read = group.add(this)
        return@CallGroup { response: JmapResponse -> read(response).emails }
    }
}

/** The [emails] of a thread, and [others] asked for by their ids in the same request. */
internal class ThreadWith(
    val emails: List<EmailObject>,
    val others: List<EmailObject>,
)

/**
 * [threadEmails], and in the same request, as far as the server's limits allow, the emails of
 * [others]. Those the server does not have or refuses to send are left out.
 */
internal suspend fun MailAccount.threadWith(
    emailId: String,
    properties: List<String>,
    others: List<EmailsToRead>,
): ThreadWith {
    val alongside =
        others
            .flatMap { read -> read.ids.chunked(session.getBatch).map { emailGroup(it, read.properties) } }
            .map { group ->
                CallGroup(group.size) {
                    val read = group.add(this)
                    return@CallGroup { response: JmapResponse -> ThreadPart(unlessRefused { read(response) }) }
                }
            }
    val parts = connection.sendAll(listOf(threadPart(listOf(emailId), properties)) + alongside)
    val thread = parts.first()
    return ThreadWith(
        emails = thread.emails ?: emails(thread.unread, properties),
        others = parts.drop(1).flatMap { it.emails.orEmpty() },
    )
}

/** The Emails [ids] with [properties], in as few requests as the server's limits allow. */
internal suspend fun MailAccount.emails(
    ids: List<String>,
    properties: List<String>,
): List<EmailObject> = connection.sendAll(ids.chunked(session.getBatch).map { emailGroup(it, properties) }).flatten()

/** What one call group read: its [emails], or null when the server refused them, and then the [unread] ids. */
private class ThreadPart(
    val emails: List<EmailObject>?,
    val unread: List<String> = emptyList(),
)

private fun MailAccount.threadPart(
    emailIds: List<String>,
    properties: List<String>,
): CallGroup<ThreadPart> =
    CallGroup(size = THREAD_CALLS) {
        val threads = threadsOf(id, emailIds)
        val emails = call(GetMethod(EmailType, id, JmapIds.Result(threads.resultOf("/list/*/emailIds")), properties))
        return@CallGroup { response: JmapResponse ->
            val read = unlessRefused { response[emails].list }
            ThreadPart(read, unread = if (read == null) response[threads].list.flatMap { it.emailIds } else emptyList())
        }
    }

/**
 * The Email ids of the thread of [emailId], oldest first, from `Email/get` of its `threadId` and
 * `Thread/get` chained in one request. Empty when the server has no such email.
 */
internal suspend fun MailAccount.threadEmailIds(emailId: String): List<String> =
    connection
        .request { threadsOf(id, listOf(emailId)) }
        .list
        .flatMap { it.emailIds }

/** `Email/get` of [ids] with [properties], to send among others. */
private fun MailAccount.emailGroup(
    ids: List<String>,
    properties: List<String>,
): CallGroup<List<EmailObject>> =
    CallGroup(size = 1) {
        val emails = call(GetMethod(EmailType, id, JmapIds.Of(ids), properties))
        return@CallGroup { response: JmapResponse -> response[emails].list }
    }

/** `Email/get` of the `threadId` of [emailIds], and `Thread/get` of those threads by back-reference. */
private fun JmapRequestBuilder.threadsOf(
    accountId: String,
    emailIds: List<String>,
): JmapCall<GetResult<ThreadObject>> {
    val original = call(GetMethod(EmailThreadType, accountId, JmapIds.Of(emailIds), THREAD_ID_PROPERTIES))
    return call(GetMethod(ThreadType, accountId, JmapIds.Result(original.resultOf("/list/*/threadId"))))
}

/** The calls of [threadPart]: `threadId`, the thread, and its emails. */
private const val THREAD_CALLS = 3

private val THREAD_ID_PROPERTIES = listOf("id", "threadId")
