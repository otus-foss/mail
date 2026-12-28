package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.ThreadObject
import com.otusfoss.mail.core.mail.objects
import com.otusfoss.mail.core.messages.data.KeptMail
import com.otusfoss.mail.core.messages.data.READ_WITH_MEMBER
import com.otusfoss.mail.core.messages.data.READ_WITH_ROW
import com.otusfoss.mail.core.messages.data.WantedMail

/**
 * What [rowIds] need that the cache lacks or that [emails] and [threads] say changed. Every
 * cached email or thread that changed is brought up to date too, so other lists stay current.
 */
internal suspend fun MailCache.wantedMail(
    loginId: String,
    rowIds: Set<String>,
    emails: ObjectChanges,
    threads: ObjectChanges,
): WantedMail {
    if (emails.reset) return wantedAfterReset(loginId, rowIds)
    val held = cachedEmails(loginId, CacheKind.Email, rowIds + emails.changed)
    val changedRows = held.filterKeys { it in emails.changed }
    val keptRows = changedRows.readWith(READ_WITH_ROW)
    val changedMembers = cachedEmails(loginId, CacheKind.Member, emails.changed)
    val keptMembers = changedMembers.readWith(READ_WITH_MEMBER)
    val rowThreads = (held - (changedRows.keys - keptRows.keys)).threadIds()
    val heldThreads = if (threads.reset) emptyMap() else cachedThreads(loginId, rowThreads - threads.changed)
    // A thread mostly holds its own row, which was just read.
    val threadEmails = heldThreads.memberIds()
    val memberIds = threadEmails - held.keys
    val unheldMembers = memberIds - heldIds(loginId, CacheKind.Member, memberIds)
    val changedThreads = if (threads.reset) emptySet() else heldIds(loginId, CacheKind.Thread, threads.changed)
    return WantedMail(
        rows = rowIds - held.keys + (changedRows.keys - keptRows.keys),
        threads = rowThreads - heldThreads.keys + changedThreads,
        members =
            unheldMembers - heldIds(loginId, CacheKind.Email, unheldMembers) + (changedMembers.keys - keptMembers.keys),
        // Some servers leave a thread that grew out of `Thread/changes`, such as James.
        keptThreads = keptRows.threadIds().intersect(heldThreads.keys),
        kept = KeptMail(keptRows, keptMembers),
        held = threadEmails,
    )
}

/**
 * What [rowIds] need when the server cannot say what changed. The cached rows and the emails of
 * their threads are still right but for their marks, and the threads may have other emails.
 */
private suspend fun MailCache.wantedAfterReset(
    loginId: String,
    rowIds: Set<String>,
): WantedMail {
    val rows = cachedEmails(loginId, CacheKind.Email, rowIds).readWith(READ_WITH_ROW)
    val threadIds = rows.threadIds()
    val memberIds = cachedThreads(loginId, threadIds).memberIds()
    val members = cachedEmails(loginId, CacheKind.Member, memberIds).readWith(READ_WITH_MEMBER)
    return WantedMail(
        rows = rowIds - rows.keys,
        members = memberIds - members.keys - rowIds,
        keptThreads = threadIds,
        kept = KeptMail(rows, members, checked = true),
    )
}

private suspend fun MailCache.cachedEmails(
    loginId: String,
    kind: CacheKind,
    ids: Set<String>,
) = objects(loginId, kind, EmailObject.serializer(), ids)

private suspend fun MailCache.cachedThreads(
    loginId: String,
    ids: Set<String>,
) = objects(loginId, CacheKind.Thread, ThreadObject.serializer(), ids)

/** Which of [ids] the cache holds as [kind]. */
internal suspend fun MailCache.heldIds(
    loginId: String,
    kind: CacheKind,
    ids: Set<String>,
): Set<String> = if (ids.isEmpty()) emptySet() else read(loginId, kind, ids).keys

/** The copies read with the properties [readWith] stands for, whose marks alone can be out of date. */
private fun Map<String, EmailObject>.readWith(readWith: Int) = filterValues { it.readWith == readWith }

private fun Map<String, EmailObject>.threadIds() = values.map { it.threadId }.filter { it.isNotEmpty() }.toSet()

private fun Map<String, ThreadObject>.memberIds() = values.flatMap { it.emailIds }.toSet()
