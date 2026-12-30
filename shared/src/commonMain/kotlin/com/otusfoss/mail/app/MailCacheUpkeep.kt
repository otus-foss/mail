package com.otusfoss.mail.app

import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.TrimCutoffs
import com.otusfoss.mail.core.files.DownloadFolderException
import com.otusfoss.mail.core.settings.domain.KeepMail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * Drops cached bodies, pages and Inbox categories that their account no longer keeps at [now], records of
 * what a mail's dates were [DATES_RETENTION] after their last date, and downloaded attachments not
 * kept offline and unused for [ATTACHMENT_RETENTION], so none grows without bound. Older mail is
 * sorted again when a list shows it. Relay images of accounts whose removal could not delete them
 * go too. Call it once at start; it runs off the main thread. See docs/storage.md.
 */
suspend fun MailServices.trimCache(now: Instant = Clock.System.now()) {
    trimMail(now)
    trimDateRecords(now)
    trimDateDecisions(now)
    retention.trim((now - ATTACHMENT_RETENTION).toEpochMilliseconds())
    forgetRemovedImages()
}

/** Drops the records of mail whose last date is more than [DATES_RETENTION] past [now]. */
private suspend fun MailServices.trimDateRecords(now: Instant) {
    try {
        cache.trim(CacheKind.Dates, TrimCutoffs((now - DATES_RETENTION).toEpochMilliseconds()))
    } catch (expected: CacheStorageException) {
        // What stays goes at the next trim.
    }
}

/**
 * Drops what the user made of mails whose last date is more than [DATES_RETENTION] past [now]
 * and whose record is gone, and writes only when some went. A later finder can read a later day in
 * a mail the device still has, which the decision goes on to overrule. Call it after the records
 * were trimmed.
 */
private suspend fun MailServices.trimDateDecisions(now: Instant) {
    val store = stores.dates ?: return
    val oldest = (now - DATES_RETENTION).toLocalDateTime(TimeZone.currentSystemDefault()).date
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
 * Drops the cached bodies, pages and Inbox categories of mail that arrived longer before [now] than its
 * account keeps mail, as a start does and as choosing a shorter time does. The body of a mail with
 * a file kept offline stays, since the file opens only from it. A device that is busy or failing
 * drops nothing; the next trim tries again.
 */
internal suspend fun MailServices.trimMail(now: Instant = Clock.System.now()) {
    val cutoffs =
        trimCutoffs(
            host
                .savedBehavior()
                ?.behavior
                ?.keepMail
                .orEmpty(),
            now,
        )
    try {
        // Unlike logins(), this fails when the saved logins cannot be read.
        val spared = withContext(Dispatchers.IO) { retention.mailWithKeptFiles(notificationLogins().map { it.id }) }
        cache.trim(CacheKind.Body, cutoffs, spared)
        cache.trim(CacheKind.Page, cutoffs)
        cache.trim(CacheKind.Category, cutoffs)
    } catch (expected: CacheStorageException) {
        // What stays goes at the next trim.
    } catch (expected: DownloadFolderException) {
        // Without the kept files, their mail could go.
    } catch (expected: LoginStoreException) {
        // Without the logins, nothing says whose files are kept.
    }
}

private fun trimCutoffs(
    choices: Map<String, KeepMail>,
    now: Instant,
): TrimCutoffs {
    fun cutoff(keep: KeepMail): Long? = keep.age?.let { (now - it).toEpochMilliseconds() }
    return TrimCutoffs(
        default = checkNotNull(cutoff(KeepMail.Default)),
        byLogin = choices.mapValues { cutoff(it.value) },
    )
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

/** How long a record of a mail's dates, and what the user made of them, stay after the last day they named. */
private val DATES_RETENTION = 90.days

/** How long a downloaded attachment that is not kept offline stays after it was last used. */
private val ATTACHMENT_RETENTION = 7.days
