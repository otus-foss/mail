package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapConnection
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.JmapRequestBuilder
import com.otusfoss.core.jmap.JmapResponse
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheWrite
import com.otusfoss.mail.core.mail.AUTO_SUBMITTED_PROPERTY
import com.otusfoss.mail.core.mail.EMAIL_PROPERTIES
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.LIST_ID_PROPERTY
import com.otusfoss.mail.core.mail.LIST_UNSUBSCRIBE_PROPERTY
import com.otusfoss.mail.core.mail.ThreadObject
import com.otusfoss.mail.core.mail.ThreadType
import com.otusfoss.mail.core.mail.putObject
import com.otusfoss.mail.core.mail.unlessRefused

/**
 * What a list still needs from the server: [rows] to read with every row property, [threads] of
 * rows the device already holds, and thread [members] to read with only what a row counts. The
 * emails of [kept] only need their marks. Of [keptThreads], whose emails are mostly in [kept], only
 * the emails that are in neither [kept] nor [held] are read.
 */
internal class WantedMail(
    val rows: Set<String>,
    val threads: Set<String> = emptySet(),
    val members: Set<String> = emptySet(),
    val keptThreads: Set<String> = emptySet(),
    val kept: KeptMail = KeptMail(),
    val held: Set<String> = emptySet(),
) {
    val isEmpty: Boolean
        get() = listOf(rows, threads, members, keptThreads, kept.ids).all { it.isEmpty() }
}

/**
 * Row emails, threads, and thread member emails the server sent, and the emails of [threads] it
 * would not send in one call, which [unreadMembers] lists. With [otherMail], ids the device holds
 * stand for other emails now.
 */
internal class FetchedMail(
    val rows: List<EmailObject> = emptyList(),
    val threads: List<ThreadObject> = emptyList(),
    val members: List<EmailObject> = emptyList(),
    val unreadMembers: List<String> = emptyList(),
    val otherMail: Boolean = false,
)

/**
 * Reads [wanted] in as few requests as the server allows (RFC 8621, sections 3 and 4.2). Each
 * `Email/get` of rows chains `Thread/get` of their threads and an `Email/get` of those threads'
 * emails by back-reference, so new rows arrive with their conversations. When the server refuses
 * the back-referenced emails, for example because the threads hold more emails than one `/get` may
 * return (`requestTooLarge`, RFC 8620, section 5.1), they follow in calls of at most
 * `maxObjectsInGet` ids. When it refuses a thread call, those rows stand for their own emails.
 * The marks go last, so a kept email never gets older ones than the other calls read. When they
 * show that kept ids stand for other emails now, every row is read in full instead.
 */
internal suspend fun JmapConnection.fetchMail(
    accountId: String,
    wanted: WantedMail,
): FetchedMail {
    val chunk = session().getBatch
    val groups =
        wanted.rows.chunked(chunk).map { rowGroup(accountId, it) } +
            wanted.threads.chunked(chunk).map { threadGroup(accountId, it) } +
            wanted.members.chunked(chunk).map { memberGroup(accountId, it) } +
            wanted.keptThreads.chunked(chunk).map { keptThreadGroup(accountId, it) } +
            wanted.kept.ids
                .chunked(chunk)
                .map { markGroup(accountId, it, wanted.kept) }
    val parts = sendAll(groups)
    if (parts.any { it.otherMail }) return fetchMail(accountId, WantedMail(wanted.rows + wanted.kept.rows.keys))
    val read = wanted.kept.ids + parts.flatMap { it.members }.map { it.id }
    val unread = parts.flatMap { it.unreadMembers }.distinct() - read - wanted.held
    val later = sendAll(unread.chunked(chunk).map { memberGroup(accountId, it) })
    return FetchedMail(
        rows = parts.flatMap { it.rows },
        threads = parts.flatMap { it.threads },
        members = (parts + later).flatMap { it.members },
    )
}

/** Saves [fetched] for the list, each email under its received time so old mail can be trimmed. */
internal fun CacheWrite.saveMail(fetched: FetchedMail) {
    fetched.rows.forEach { putEmail(CacheKind.Email, it.copy(readWith = READ_WITH_ROW)) }
    fetched.members.forEach { putEmail(CacheKind.Member, it.copy(readWith = READ_WITH_MEMBER)) }
    fetched.threads.forEach { putObject(CacheKind.Thread, it.id, ThreadObject.serializer(), it) }
}

private fun CacheWrite.putEmail(
    kind: CacheKind,
    email: EmailObject,
) = putObject(kind, email.id, EmailObject.serializer(), email, email.receivedMillis)

private fun rowGroup(
    accountId: String,
    ids: List<String>,
): CallGroup<FetchedMail> =
    CallGroup(size = ROW_CALLS) {
        val rows = call(GetMethod(EmailType, accountId, JmapIds.Of(ids), EMAIL_PROPERTIES))
        val readThreads = threadCalls(accountId, JmapIds.Result(rows.resultOf("/list/*/threadId")))
        return@CallGroup { response: JmapResponse -> readThreads(response).withRows(response[rows].list) }
    }

private fun threadGroup(
    accountId: String,
    ids: List<String>,
): CallGroup<FetchedMail> = CallGroup(size = THREAD_CALLS) { threadCalls(accountId, JmapIds.Of(ids)) }

/** `Thread/get` of [ids] without their emails, which all count as unread until compared with the kept ones. */
private fun keptThreadGroup(
    accountId: String,
    ids: List<String>,
): CallGroup<FetchedMail> =
    CallGroup(size = 1) {
        val found = call(GetMethod(ThreadType, accountId, JmapIds.Of(ids)))
        return@CallGroup { response: JmapResponse ->
            val threads = unlessRefused { response[found].list }.orEmpty()
            FetchedMail(threads = threads, unreadMembers = threads.flatMap { it.emailIds })
        }
    }

private fun memberGroup(
    accountId: String,
    ids: List<String>,
): CallGroup<FetchedMail> =
    CallGroup(size = 1) {
        val members = call(GetMethod(EmailType, accountId, JmapIds.Of(ids), MEMBER_PROPERTIES))
        return@CallGroup { response: JmapResponse ->
            FetchedMail(members = unlessRefused { response[members].list }.orEmpty())
        }
    }

/** `Thread/get` of [threads], and an `Email/get` of their emails by back-reference. */
private fun JmapRequestBuilder.threadCalls(
    accountId: String,
    threads: JmapIds,
): (JmapResponse) -> FetchedMail {
    val found = call(GetMethod(ThreadType, accountId, threads))
    val members =
        call(GetMethod(EmailType, accountId, JmapIds.Result(found.resultOf("/list/*/emailIds")), MEMBER_PROPERTIES))
    return { response ->
        val threads = unlessRefused { response[found].list }.orEmpty()
        val read = unlessRefused { response[members].list }
        val unread = if (read == null) threads.flatMap { it.emailIds } else emptyList()
        FetchedMail(threads = threads, members = read.orEmpty(), unreadMembers = unread)
    }
}

private fun FetchedMail.withRows(rows: List<EmailObject>) = FetchedMail(rows, threads, members, unreadMembers)

/** When the email arrived, in epoch milliseconds, for the cache to trim old mail by. */
internal val EmailObject.receivedMillis: Long?
    get() = received?.toEpochMilliseconds()

/** What a conversation row reads from each email of its thread. */
internal val MEMBER_PROPERTIES =
    listOf(
        "id",
        "threadId",
        "from",
        "to",
        "cc",
        "receivedAt",
        "keywords",
        "mailboxIds",
        "hasAttachment",
        "attachments",
        LIST_ID_PROPERTY,
        LIST_UNSUBSCRIBE_PROPERTY,
        AUTO_SUBMITTED_PROPERTY,
    )

/** What [EmailObject.readWith] says of row and member copies this release saves. */
internal val READ_WITH_ROW = EMAIL_PROPERTIES.hashCode()
internal val READ_WITH_MEMBER = MEMBER_PROPERTIES.hashCode()

private const val ROW_CALLS = 3
private const val THREAD_CALLS = 2
