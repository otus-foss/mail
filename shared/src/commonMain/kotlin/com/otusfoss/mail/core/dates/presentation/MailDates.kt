package com.otusfoss.mail.core.dates.presentation

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.dates.domain.DateDecision
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.SpokenFor
import com.otusfoss.mail.core.dates.domain.datesThatCount
import com.otusfoss.mail.core.dates.domain.soonestFirst
import com.otusfoss.mail.core.dates.domain.spokenFor
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import kotlin.time.Duration

/**
 * The dates in mail, for every screen: what the device found and what the user made of it, which is
 * written to [store] before it shows. While [enabled] is false it answers nothing and keeps what it
 * has. One per process. It is Compose state, read while drawing, and every change of it happens on
 * one thread, the main one, which its caller sees to.
 */
class MailDates(
    private val store: DeviceStore<MessageKey, DateDecision>? = null,
    private val enabled: () -> Boolean = { true },
) {
    private var records by mutableStateOf(emptyMap<MessageKey, DateRecord>())
    private var decisions by mutableStateOf(store?.read().orEmpty())
    private val counted by derivedStateOf { datesThatCount(records, decisions) }

    /** How often each login was forgotten, so an undo from before a removal does nothing. */
    private val removals = mutableMapOf<String, Int>()

    /** Every date of [mail], past ones too; none while the switch is off. */
    operator fun get(mail: MessageKey): List<MailDate> = if (enabled()) counted[mail].orEmpty() else emptyList()

    /** What [mail] speaks for among its conversation's older mail; nothing while the switch is off. */
    fun speaksFor(mail: MessageKey): SpokenFor {
        if (!enabled()) return SpokenFor()
        // Removing leaves no date, so the kinds the user took off are those the mail was found with.
        val removed = records[mail]?.found?.dates.takeIf { decisions[mail]?.dates?.isEmpty() == true }
        return spokenFor(
            dates = counted[mail].orEmpty(),
            removed = removed.orEmpty().map { it.kind }.toSet(),
            callsOffVisit = records[mail]?.found?.callsOffVisit == true,
        )
    }

    /** How long the one-time code in [mail] works; null when the mail does not say or the switch is off. */
    fun codeLifetime(mail: MessageKey): Duration? = if (enabled()) records[mail]?.found?.codeLifetime else null

    /** Takes in what the finder read, by email id. A mail read again replaces what it had. */
    fun add(
        loginId: String,
        records: Map<String, DateRecord>,
    ) = add(ReadRecords(loginId, records))

    /** As the other [add], for records a caller made ready off the main thread. */
    internal fun add(read: ReadRecords) {
        records = records - read.empty + read.found
    }

    /**
     * Puts [to] in the place of [from], and keeps this mail's dates as they are from then on. When the
     * mail was read again meanwhile and [from] is gone, [to] takes the place of the dates of the same
     * kind and booking, so that the new reading does not stay beside it.
     */
    fun change(
        mail: MessageKey,
        from: MailDate,
        to: MailDate,
    ) {
        decide(mail) { dates -> (dates.without(from) + to).distinct().soonestFirst() }
    }

    /**
     * Takes every date off [mail]; one with none left is not touched. Calling the result puts them
     * back as they were, and nothing else.
     */
    fun remove(mail: MessageKey): () -> Unit {
        val before = current[mail]?.dates
        if ((before ?: counted[mail]).isNullOrEmpty()) return {}
        val removal = removals[mail.loginId]
        decide(mail) { emptyList() }
        return {
            val decision = current[mail]
            if (decision != null && removals[mail.loginId] == removal) write(mail, decision.copy(dates = before))
        }
    }

    /** Drops what it holds of a removed account. */
    fun forget(loginId: String) {
        removals[loginId] = (removals[loginId] ?: 0) + 1
        records = records.filterKeys { it.loginId != loginId }
        val saved = current
        val kept = saved.filterKeys { it.loginId != loginId }
        if (kept.size < saved.size) store?.write(kept)
        decisions = kept
    }

    /** The logins anything is here of, so that forgetting one of them has something to drop. */
    internal val logins: Set<String> get() = (records.keys + decisions.keys).map { it.loginId }.toSet()

    /**
     * Decides that [mail] has what [change] makes of its dates, unless it never had one. The
     * decision lasts until the last day any of them named, those replaced and those found too, so
     * it does not go while a date it overrules is still ahead.
     */
    private fun decide(
        mail: MessageKey,
        change: (List<MailDate>) -> List<MailDate>,
    ) {
        val before = current[mail]
        val shown = before?.dates ?: counted[mail].orEmpty()
        val dates = change(shown)
        val named = shown + dates + records[mail]?.found?.dates.orEmpty()
        val until = (named.map { it.day } + listOfNotNull(before?.until)).maxOrNull() ?: return
        write(mail, before?.copy(dates = dates, until = until) ?: DateDecision(dates, until))
    }

    /** The store's current content, which may no longer hold what was read before. */
    private val current: Map<MessageKey, DateDecision> get() = store?.read() ?: decisions

    /** Keeps [decision] for [mail], or none once it says nothing. */
    private fun write(
        mail: MessageKey,
        decision: DateDecision,
    ) {
        val saved = current
        val next = if (decision.isEmpty) saved - mail else saved + (mail to decision)
        store?.write(next)
        decisions = next
    }
}

/**
 * What was read of [loginId]'s mail, ready for [MailDates]: the records with findings by mail, and
 * the mails that give nothing now. Making one touches no state, so it can run off the main thread,
 * which thousands of records would hold up.
 */
internal class ReadRecords(
    loginId: String,
    records: Map<String, DateRecord>,
) {
    val found: Map<MessageKey, DateRecord>
    val empty: Set<MessageKey>

    init {
        val (with, without) = records.entries.partition { it.value.hasFindings }
        found = with.associate { MessageKey(loginId, it.key) to it.value }
        empty = without.mapTo(HashSet()) { MessageKey(loginId, it.key) }
    }
}

/** These dates without [from], or, when a reread took [from] away, without those of its kind and booking. */
private fun List<MailDate>.without(from: MailDate): List<MailDate> =
    if (from in this) this - from else filterNot { it.kind == from.kind && it.booking == from.booking }
