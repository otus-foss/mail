package com.otusfoss.mail.app

import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.dates.data.DateFiles
import com.otusfoss.mail.core.dates.data.DateRecords
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.dates.presentation.ReadRecords
import com.otusfoss.mail.core.dates.presentation.add
import com.otusfoss.mail.core.dates.presentation.prepare
import kotlinx.coroutines.Dispatchers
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
            if (judged != usesModel()) {
                judged = usesModel()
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
        val counting = if (usesModel()) records else records.mapValues { it.value.withoutJudge() }
        // Grouping thousands of records takes a while, so it happens before the main thread takes them.
        val addition = withContext(Dispatchers.Default) { kept.prepare(ReadRecords(loginId, counting)) }
        withContext(main) { kept.add(addition) }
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
