package com.otusfoss.mail.app

import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.dates.data.DateFiles
import com.otusfoss.mail.core.dates.data.DateRecords
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.dates.presentation.ReadRecords
import com.otusfoss.mail.core.dates.presentation.add
import com.otusfoss.mail.core.dates.presentation.prepare
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext

/**
 * Hands the [records] of mail to [kept], which changes on [main] only: those saved before, and those
 * read from now on. What a judge found goes along only while the user has the date model on.
 */
internal class ShownDates(
    private val kept: MailDates,
    private val cache: MailCache,
    private val records: DateRecords,
    private val files: DateFiles,
    private val main: CoroutineContext,
    private val usesModel: () -> Boolean,
    private val logins: suspend () -> List<String>?,
) {
    private val loading = Mutex()

    /** The logins whose saved records were shown; [loaded] once every saved login is among them. */
    private val shown = mutableSetOf<String>()
    private var loaded = false

    /** Whether what is [shown] has the dates a judge found. */
    private var judged = false

    /** Whether anything went to [kept], which a removal then has to take back on [main]. */
    @Volatile
    var handedOver = false
        private set

    /**
     * Shows the records saved before. It does so once per process, and again when the user turns the
     * date model on or off. A caller waits until it is done.
     */
    suspend fun load() =
        loading.withLock {
            val uses = usesModel()
            if (judged != uses) {
                if (!uses) hideJudged()
                judged = uses
                shown.clear()
                loaded = false
            }
            if (!loaded) loaded = showTheRest()
        }

    /** Shows what is saved of [loginId] again, whose new credentials ended a load under way. */
    suspend fun reload(loginId: String) =
        loading.withLock {
            if (loaded) {
                showSaved(loginId)
                loaded = loginId in shown
            }
        }

    /** Shows [records]. Call it while the account is held, so that a removal cancels it. */
    suspend fun show(
        loginId: String,
        records: Map<String, DateRecord>,
    ) {
        files.note(loginId, records)
        if (records.isEmpty()) return
        handedOver = true
        // A list may wait for the saved records; those just read are work done ahead.
        val preparing = CpuScheduler.shared.inherited(WorkPriority.High)
        do {
            val uses = usesModel()
            val counting = if (uses) records else records.mapValues { it.value.withoutJudge() }
            // Grouping thousands of records takes a while, so it happens before the main thread takes them.
            val addition = withContext(preparing) { kept.prepare(ReadRecords(loginId, counting)) }
            // The switch can be turned meanwhile, on this thread.
            val current = withContext(main) { (usesModel() == uses).also { if (it) kept.add(addition) } }
        } while (!current)
    }

    /** Shows the mails with a judge's dates without them, also those the cache has lost since. */
    private suspend fun hideJudged() =
        withContext(main) { kept.shown.records }
            .filterValues { it.isJudged }
            .entries
            .groupBy({ it.key.loginId }, { it.key.emailId to it.value })
            .forEach { (loginId, records) ->
                whileAccountStays { cache.withAccount(loginId) { show(loginId, records.toMap()) } }
            }

    /**
     * Shows each saved login not shown yet, and tells whether all are now. What cannot be read now,
     * as the logins before the first unlock, is tried again by the next call.
     */
    private suspend fun showTheRest(): Boolean {
        val saved = logins() ?: return false
        saved.filterNot { it in shown }.forEach { showSaved(it) }
        return shown.containsAll(saved)
    }

    private suspend fun showSaved(loginId: String) =
        whileAccountStays {
            cache.withAccount(loginId) {
                records.saved(loginId)?.let {
                    show(loginId, it)
                    shown += loginId
                }
            }
        }
}
