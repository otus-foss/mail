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
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * Drops cached bodies and Inbox categories that their account no longer keeps at [now], and
 * downloaded attachments not kept offline and unused for [ATTACHMENT_RETENTION], so none grows
 * without bound. Older mail is sorted again when a list shows it. Relay images of accounts whose
 * removal could not delete them go too. Call it once at start; it runs off the main thread. See
 * docs/storage.md.
 */
suspend fun MailServices.trimCache(now: Instant = Clock.System.now()) {
    trimMail(now)
    retention.trim((now - ATTACHMENT_RETENTION).toEpochMilliseconds())
    forgetRemovedImages()
}

/**
 * Drops the cached bodies and Inbox categories of mail that arrived longer before [now] than its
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

/** How long a downloaded attachment that is not kept offline stays after it was last used. */
private val ATTACHMENT_RETENTION = 7.days
