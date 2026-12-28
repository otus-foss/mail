package com.otusfoss.mail.app

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.dates.presentation.datesFrom
import com.otusfoss.mail.core.dates.presentation.events
import com.otusfoss.mail.core.dates.presentation.withEventOn
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.data.ListDates
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlin.coroutines.CoroutineContext

/** The dates in mail as a list's source reads them from [kept], which changes on [main] only. */
internal class KeptListDates(
    private val kept: MailDates,
    private val cache: MailCache,
    private val main: CoroutineContext,
    private val loadKept: suspend () -> Unit,
) : ListDates {
    override fun withEventOn(days: ClosedRange<LocalDate>) = kept.withEventOn(days)

    override fun withDateFrom(day: LocalDate) = kept.datesFrom(day).keys

    override fun dates(mail: MessageKey) = kept[mail]

    override fun events(mail: MessageKey) = kept.events(mail)

    override fun speaksFor(mail: MessageKey) = kept.speaksFor(mail)

    override fun putAway(mail: MessageKey) = kept.decisions[mail]?.awayUntil

    override fun changed(mail: MessageKey) =
        kept.decisions[mail]?.let { it.dates != null && it.awayUntil == null } == true

    override suspend fun load() = loadKept()

    /** The record, body and page go too, or the next run would read the mail again. */
    override suspend fun gone(mails: Set<MessageKey>) {
        if (mails.isEmpty()) return
        withContext(main) { kept.drop(mails) }
        mails.groupBy({ it.loginId }, { it.emailId }).forEach { (loginId, ids) ->
            whileAccountStays {
                cache.withAccount(loginId) { account -> account.forget(loginId, ids) }
            }
        }
    }
}

private suspend fun MailCache.forget(
    loginId: String,
    ids: List<String>,
) = try {
    write(loginId) {
        remove(CacheKind.Dates, ids)
        remove(CacheKind.Body, ids)
        remove(CacheKind.Page, ids)
    }
} catch (expected: CacheStorageException) {
    // The next load finds them gone again.
}
