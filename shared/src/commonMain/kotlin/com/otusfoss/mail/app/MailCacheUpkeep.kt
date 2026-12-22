package com.otusfoss.mail.app

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * Drops cached bodies and Inbox categories of mail received more than [BODY_RETENTION] before
 * [now], records of what a mail's dates were that long after their last date, and downloaded
 * attachments not kept offline and unused for [ATTACHMENT_RETENTION], so none grows without bound.
 * Older mail is sorted again when a list shows it. Relay images of accounts whose removal could not
 * delete them go too. Call it once at start; it runs off the main thread. See docs/storage.md.
 */
suspend fun MailServices.trimCache(now: Instant = Clock.System.now()) {
    val oldMail = (now - BODY_RETENTION).toEpochMilliseconds()
    cache.trim(CacheKind.Body, oldMail)
    cache.trim(CacheKind.Category, oldMail)
    cache.trim(CacheKind.Dates, oldMail)
    retention.trim((now - ATTACHMENT_RETENTION).toEpochMilliseconds())
    trimDateDecisions(now)
    forgetRemovedImages()
}

/**
 * Drops what the user made of mails whose last date is more than [DECISION_RETENTION] past [now]
 * and whose record is gone, and writes only when some went. A later finder can read a later day in
 * a mail the device still has, which the decision goes on to overrule. Call it after the records
 * were trimmed.
 */
private suspend fun MailServices.trimDateDecisions(now: Instant) {
    val store = stores.dates ?: return
    val oldest = (now - DECISION_RETENTION).toLocalDateTime(TimeZone.currentSystemDefault()).date
    // The user's steps are written on the main thread, so none made meanwhile is lost to this.
    val past = withContext(main) { store.read().filterValues { it.until < oldest }.keys }
    val recorded = past.map { it.loginId }.distinct().associateWith { recordedIds(it) }
    val gone = past.filterTo(HashSet()) { recorded[it.loginId]?.contains(it.emailId) == false }
    withContext(main) {
        val saved = store.read()
        val kept = saved.filterNot { (mail, decision) -> mail in gone && decision.until < oldest }
        if (kept.size < saved.size) store.write(kept)
    }
}

/** The mails of [loginId] with a record; null when the cache cannot be read now, so nothing goes. */
private suspend fun MailServices.recordedIds(loginId: String): Set<String>? =
    try {
        cache.ids(loginId, CacheKind.Dates)
    } catch (expected: CacheStorageException) {
        null
    }

/**
 * Deletes the relay images of logins no longer saved, which a removal could not delete, without
 * building the relay route. No saved login may mean a login store that could not be read, so then
 * nothing goes.
 */
private suspend fun MailServices.forgetRemovedImages() {
    val images = stores.images.cache ?: return
    images.forgetAllBut { logins().map { it.id }.ifEmpty { null } }
}

/** How long what the user made of a mail's dates stays after the last day they named. */
private val DECISION_RETENTION = 90.days

/** How long a cached body stays after its mail arrived. Opening older mail fetches it again. */
private val BODY_RETENTION = 90.days

/** How long a downloaded attachment that is not kept offline stays after it was last used. */
private val ATTACHMENT_RETENTION = 7.days
