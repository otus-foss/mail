package com.otusfoss.mail.feature.outofoffice.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.core.dateformat.currentLocalDate
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.feature.outofoffice.domain.OutOfOfficeReply
import com.otusfoss.mail.feature.outofoffice.domain.OutOfOfficeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate

/** An account that can reply automatically, with its reply as the pages show it. */
data class ReplyAccount(
    val id: String,
    val name: String,
    val reply: OutOfOfficeReply,
)

/**
 * Every account's automatic reply. Changes show at once and save one after the other per account;
 * a message saves [MESSAGE_PAUSE_MILLIS] after the last letter, or when its page closes. A failed
 * save shows what the server has, keeps the typed message, and offers Retry in [toasts], so
 * [scope] and this state must outlive the pages.
 */
class OutOfOfficeState(
    private val repository: OutOfOfficeRepository,
    private val scope: CoroutineScope,
    private val toasts: ToastState,
    private val today: () -> LocalDate = ::currentLocalDate,
) {
    /** The accounts whose server can reply, once it said so. */
    var accounts by mutableStateOf<List<ReplyAccount>>(emptyList())
        private set

    /** The accounts whose rules would stop if their reply were on. */
    var blocked by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Goes up each time a reply was turned on, which can rewrite the account's rules script. */
    var turnedOn by mutableIntStateOf(0)
        private set

    /** What the server has, by account. */
    private val saved = mutableMapOf<String, OutOfOfficeReply>()
    private val locks = mutableMapOf<String, Mutex>()
    private val typing = mutableMapOf<String, Job>()
    private var refreshing: Job? = null

    /** By account, what saves may or may not have left on a server that then could not be read. */
    private val unsure = mutableMapOf<String, OutOfOfficeReply>()

    /** Counts each account's edits and saves, so a read that began before one does not undo it. */
    private val versions = mutableMapOf<String, Int>()

    /** Reads every reply again, except where an edit has not reached the server. */
    fun refresh() {
        // An earlier read may still name an account that has been removed since.
        refreshing?.cancel()
        refreshing =
            scope.launch {
                val before = versions.toMap()
                val read = repository.replies()
                ensureActive()
                accounts =
                    read.mapNotNull { account ->
                        val id = account.accountId
                        val current = accounts.reply(id)
                        val edited = versions[id] != before[id] || (current != null && current != saved[id])
                        val fresh = account.reply?.takeIf { !edited }
                        if (fresh != null) {
                            saved[id] = fresh
                            unsure -= id
                        }
                        (fresh ?: current)?.let { ReplyAccount(id, account.accountName, it) }
                    }
            }
    }

    /** Asks the server whether the account's rules can run beside its reply; see [blocked]. */
    suspend fun checkRules(accountId: String) {
        val keeps = repository.keepsRules(accountId)
        blocked = if (keeps) blocked - accountId else blocked + accountId
    }

    fun turn(
        accountId: String,
        on: Boolean,
    ) {
        edit(accountId) { it.turned(on, today()) }
        save(accountId)
    }

    /** Replies from [firstDay] through [lastDay], or without dates until it is turned off. */
    fun setDays(
        accountId: String,
        firstDay: LocalDate?,
        lastDay: LocalDate?,
    ) {
        edit(accountId) { it.settled(today()).withDays(firstDay, lastDay) }
        save(accountId)
    }

    fun type(
        accountId: String,
        message: String,
    ) {
        edit(accountId) { it.settled(today()).copy(message = message) }
        typing[accountId]?.cancel()
        typing[accountId] =
            scope.launch {
                delay(MESSAGE_PAUSE_MILLIS)
                save(accountId)
            }
    }

    /** Saves the message at once as its page closes. A reply left without one is turned off. */
    fun leave(accountId: String) {
        typing.remove(accountId)?.cancel()
        if (accounts.reply(accountId)?.message.isNullOrBlank()) edit(accountId) { it.copy(enabled = false) }
        save(accountId)
    }

    private fun edit(
        accountId: String,
        change: (OutOfOfficeReply) -> OutOfOfficeReply,
    ) {
        versions.countUp(accountId)
        accounts = accounts.map { if (it.id == accountId) it.copy(reply = change(it.reply)) else it }
    }

    private fun save(accountId: String) {
        scope.launch { locks.getOrPut(accountId) { Mutex() }.withLock { push(accountId) } }
    }

    private suspend fun push(accountId: String) {
        val before = saved[accountId]
        val shown = accounts.reply(accountId)
        if (before == null || shown == null) return
        // While a reply is on, an emptied message waits for new text or for its page to close.
        val waits = shown.enabled && shown.message.isBlank()
        val wanted = if (waits) shown.copy(message = before.message) else shown
        // What may differ on the server is sent again, even where it matches the last known reply.
        val baseline = before.doubting(unsure[accountId], wanted)
        if (wanted == baseline) return
        val done = repository.save(accountId, baseline, wanted)
        val read = if (done) wanted else repository.reply(accountId)
        if (read == null) unsure[accountId] = wanted.doubting(unsure[accountId], before) else unsure -= accountId
        saved[accountId] = read ?: before
        versions.countUp(accountId)
        if (wanted.enabled && !before.enabled) turnedOn++
        if (done) {
            toasts.dismiss(accountId.toastGroup)
        } else {
            // A change made during the save is not part of the failure; its own save follows.
            if (accounts.reply(accountId) == shown) {
                edit(accountId) { saved.getValue(accountId).copy(message = it.message) }
            }
            showFailure(accountId, before, wanted)
        }
    }

    private fun showFailure(
        accountId: String,
        before: OutOfOfficeReply,
        wanted: OutOfOfficeReply,
    ) {
        val retry =
            UiAction("Retry") {
                edit(accountId) { wanted.copy(message = it.message) }
                save(accountId)
            }
        val text = failureText(wasOn = before.isOn(today()), on = wanted.enabled)
        toasts.show(ToastMessage(text, retry, group = accountId.toastGroup, sticky = true))
    }
}

internal fun List<ReplyAccount>.reply(accountId: String): OutOfOfficeReply? = firstOrNull { it.id == accountId }?.reply

/** This reply, with [other]'s value in each part that [wanted] leaves as it is here. */
private fun OutOfOfficeReply.doubting(
    other: OutOfOfficeReply?,
    wanted: OutOfOfficeReply,
): OutOfOfficeReply =
    if (other == null) {
        this
    } else {
        copy(
            enabled = if (enabled == wanted.enabled) other.enabled else enabled,
            firstDay = if (firstDay == wanted.firstDay) other.firstDay else firstDay,
            lastDay = if (lastDay == wanted.lastDay) other.lastDay else lastDay,
            message = if (message == wanted.message) other.message else message,
        )
    }

/** A reply whose last day has passed is off for good, so new dates do not turn it on by themselves. */
private fun OutOfOfficeReply.settled(today: LocalDate): OutOfOfficeReply = copy(enabled = isOn(today))

private fun MutableMap<String, Int>.countUp(accountId: String) {
    this[accountId] = (this[accountId] ?: 0) + 1
}

private fun failureText(
    wasOn: Boolean,
    on: Boolean,
): String =
    when {
        on && !wasOn -> "Couldn't turn on the reply"
        !on && wasOn -> "Couldn't turn off the reply"
        else -> "Couldn't save the reply"
    }

private val String.toastGroup: Any get() = "out-of-office" to this

/** Long enough that a pause between sentences saves the message, and typing itself does not. */
internal const val MESSAGE_PAUSE_MILLIS = 1_000L
