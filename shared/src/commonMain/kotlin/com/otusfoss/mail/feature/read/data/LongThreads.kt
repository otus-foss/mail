package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.mail.EMAIL_PROPERTIES
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.ThreadObject
import com.otusfoss.mail.core.mail.isDraft
import com.otusfoss.mail.core.mail.objects
import com.otusfoss.mail.core.mail.putObject
import com.otusfoss.mail.core.messages.data.emails
import com.otusfoss.mail.core.messages.data.receivedMillis
import com.otusfoss.mail.core.messages.data.threadEmails
import com.otusfoss.mail.core.messages.data.threadWith
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer

/**
 * Reads the threads of [LONG_THREAD] emails and more, and keeps their emails in [cache], so a
 * thread opened again only asks which emails it has, with their keywords and mailboxes, and for
 * the emails the device lacks. Nothing else of an Email changes (RFC 8621, section 4). The save
 * runs on [saving] and outlives the open.
 */
internal class LongThreads(
    private val cache: MailCache,
    private val saving: CoroutineScope,
) {
    /** The kept emails of [ids] with the marks the list last saved, for when the server cannot be reached. */
    suspend fun offline(
        loginId: String,
        ids: List<String>,
    ): Map<String, EmailObject> {
        val kept = cache.readable(loginId, CacheKind.Page, EmailObject.serializer(), ids)
        return cache
            .readable(loginId, CacheKind.Member, EmailObject.serializer(), kept.keys)
            .filter { (id, now) -> kept.getValue(id).receivedAt == now.receivedAt }
            .mapValues { (id, now) -> kept.getValue(id).copy(keywords = now.keywords, mailboxIds = now.mailboxIds) }
    }

    /** The emails of the thread [threadId] as the last sync saved them; none when it is not a long one. */
    suspend fun emailIds(
        loginId: String,
        threadId: String,
    ): List<String> =
        cache
            .readable(loginId, CacheKind.Thread, ThreadObject.serializer(), listOf(threadId))[threadId]
            ?.emailIds
            .orEmpty()
            .takeIf { it.size >= LONG_THREAD }
            .orEmpty()

    /** The thread of [emailId] as the server has it now. [known] are the emails the last sync saw in it. */
    suspend fun emails(
        account: MailAccount,
        emailId: String,
        known: List<String>,
    ): List<EmailObject> =
        cache.withAccount(account.login.id) { device ->
            val kept =
                device
                    .readable(account.login.id, CacheKind.Page, EmailObject.serializer(), known)
                    .filterValues { it.readWith == READ_WITH_PAGE }
            val updated = if (kept.isEmpty()) null else device.updated(account, emailId, known, kept)
            updated ?: device.wholeThread(account, emailId)
        }

    /**
     * The thread with its [kept] emails brought up to date. One request brings the thread's marks and
     * the [known] emails the device lacks. Only an email that arrived since the last sync takes
     * another. Null when a [kept] id stands for another email now, as on a server set up again.
     */
    private suspend fun MailCache.updated(
        account: MailAccount,
        emailId: String,
        known: List<String>,
        kept: Map<String, EmailObject>,
    ): List<EmailObject>? {
        val thread = account.threadWith(emailId, MARK_PROPERTIES, known - kept.keys, PAGE_PROPERTIES)
        if (thread.emails.any { kept[it.id]?.isSameMailAs(it) == false }) return null

        val held = kept + thread.others.associateBy { it.id }
        // The pages leave drafts out, so an unread one is not worth a request.
        val missing = thread.emails.filterNot { it.isDraft || it.id in held }.map { it.id }
        val read = thread.others + account.emails(missing, PAGE_PROPERTIES)
        val emails = held + read.associateBy { it.id }
        val updated =
            thread.emails.mapNotNull { now ->
                emails[now.id]?.copy(keywords = now.keywords, mailboxIds = now.mailboxIds)
            }
        save(account.login.id, updated, read, gone = kept.keys - thread.emails.map { it.id }.toSet())
        return updated
    }

    private suspend fun MailCache.wholeThread(
        account: MailAccount,
        emailId: String,
    ): List<EmailObject> {
        val emails = account.threadEmails(emailId, PAGE_PROPERTIES)
        save(account.login.id, emails, read = emails)
        return emails
    }

    /**
     * Keeps the emails just [read] for the next open and drops the [gone] ones. A [thread] with more
     * than [MAX_REFERENCES] keeps none, so it is read whole each time. A removed account's cache
     * refuses the write, which ends the save.
     */
    private fun MailCache.save(
        loginId: String,
        thread: List<EmailObject>,
        read: List<EmailObject>,
        gone: Set<String> = emptySet(),
    ) {
        val fits = thread.sumOf { email -> email.references.orEmpty().sumOf { it.length } } <= MAX_REFERENCES
        val pages = if (fits) read.filterNot { it.isDraft } else emptyList()
        val dropped = if (fits) gone else gone + thread.map { it.id }
        if (pages.isEmpty() && dropped.isEmpty()) return
        saving.launch {
            try {
                write(loginId) {
                    remove(CacheKind.Page, dropped)
                    pages.forEach {
                        val page = it.copy(readWith = READ_WITH_PAGE)
                        putObject(CacheKind.Page, it.id, EmailObject.serializer(), page, it.receivedMillis)
                    }
                }
            } catch (expected: CacheStorageException) {
                // The next open reads the emails from the server again.
            }
        }
    }
}

private suspend fun <T> MailCache.readable(
    loginId: String,
    kind: CacheKind,
    serializer: KSerializer<T>,
    ids: Collection<String>,
): Map<String, T> =
    try {
        objects(loginId, kind, serializer, ids)
    } catch (expected: CacheStorageException) {
        emptyMap()
    }

/** Whether [now], read with [MARK_PROPERTIES], still has the date and size this email had. */
private fun EmailObject.isSameMailAs(now: EmailObject) = receivedAt == now.receivedAt && size == now.size

/** What can change of an email, and what tells it from another one that got its id. */
private val MARK_PROPERTIES = listOf("id", "keywords", "mailboxIds", "receivedAt", "size")

/** What a page shows of an email, and its size to know it again by. */
private val PAGE_PROPERTIES = EMAIL_PROPERTIES + "size"

/** What [EmailObject.readWith] says of the pages this release saves. */
private val READ_WITH_PAGE = PAGE_PROPERTIES.hashCode()

/**
 * How many emails a thread needs before its pages are kept. Below it, all of them arrive on a slow
 * connection in about the time one more round trip takes.
 */
internal const val LONG_THREAD = 16

/**
 * How many characters of References a kept thread may have in all. Each email can name all emails
 * before it, so they grow with the square of the thread's length: 400 emails can have 5 MB of them.
 */
internal const val MAX_REFERENCES = 1_000_000
