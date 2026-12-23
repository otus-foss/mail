package com.otusfoss.mail.core.dates.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.dates.domain.DateDecision
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.MailStatement
import com.otusfoss.mail.core.dates.domain.TakenOff
import com.otusfoss.mail.core.dates.domain.YEARS_AHEAD
import com.otusfoss.mail.core.dates.domain.soonestFirst
import com.otusfoss.mail.core.dates.domain.takenOff
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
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
    /** Everything held. Outside this class only [add] sets it, to a grouping made ahead. */
    internal var shown by mutableStateOf(GroupedDates(emptyMap(), store?.read().orEmpty()))

    /** How often each login was forgotten, so a step from before a removal does nothing. */
    internal val removals = mutableMapOf<String, Int>()

    /** The dates of every mail; none while the switch is off. */
    internal val counted: Map<MessageKey, List<MailDate>> get() = if (enabled()) shown.counted else emptyMap()

    /** Every date of [mail], past ones too; none while the switch is off. */
    operator fun get(mail: MessageKey): List<MailDate> = counted[mail].orEmpty()

    /** What the user made of each mail's dates, which changes with their choices only. */
    val decisions: Map<MessageKey, DateDecision> get() = shown.decisions

    /** What [mail] says to its conversation; nothing while the switch is off. */
    fun speaksFor(mail: MessageKey): MailStatement {
        if (!enabled()) return MailStatement()
        val record = shown.records[mail]
        val found = record?.found
        return MailStatement(
            // Every date the mail was found with, also those taken back from it since.
            named = found?.dates.orEmpty() + decisions[mail]?.dates.orEmpty(),
            removed = decisions[mail]?.removed.orEmpty(),
            withdrawals = found?.withdrawals.orEmpty(),
            sender = record?.sender,
            judged = record?.isJudged == true && decisions[mail]?.dates == null,
        )
    }

    /** How long the one-time code in [mail] works; null when the mail does not say or the switch is off. */
    fun codeLifetime(mail: MessageKey): Duration? = if (enabled()) shown.records[mail]?.found?.codeLifetime else null

    /** Takes in what the finder read, by email id. A mail read again replaces what it had. */
    fun add(
        loginId: String,
        records: Map<String, DateRecord>,
    ) = add(prepare(ReadRecords(loginId, records)))

    /**
     * Puts [to] in the place of [from], and keeps this mail's dates as they are from then on. When the
     * mail was read again meanwhile and [from] is gone, [to] takes the place of the dates of the same
     * kind and booking, so that the new reading does not stay beside it. False when it could not be
     * saved, and then nothing changes.
     */
    fun change(
        mail: MessageKey,
        from: MailDate,
        to: MailDate,
    ): Boolean {
        val before = current[mail]
        val had = before?.dates ?: counted[mail].orEmpty()
        val dates = (had.without(from) + to).distinct().soonestFirst()
        val until = lastDay(mail, had + dates, before) ?: return true
        // A date the user changed comes up again.
        val decided =
            (before ?: DateDecision(dates, until)).copy(
                dates = dates,
                until = until,
                removed = emptySet(),
                putAway = null,
                savedForLater = null,
                takenOff = null,
            )
        return write(mapOf(mail to decided))
    }

    /** As [removeAll], for one mail. */
    fun remove(mail: MessageKey): () -> Unit = removeAll(listOf(mail))

    /**
     * Takes every date off [mails]; one with none left is not touched. Calling the result puts them
     * back as they were, and nothing else. When mail goes to Trash or Spam and takes these dates [with]
     * it, they also come back once the server refuses that, see [moveRefused].
     */
    fun removeAll(
        mails: Collection<MessageKey>,
        with: Set<String> = emptySet(),
    ): () -> Unit {
        val saved = current
        val taken =
            mails
                .filterNot { (saved[it]?.dates ?: counted[it]).isNullOrEmpty() }
                .associateWith { saved[it].takenOff(with) }
        val removal = taken.mapValues { (mail, _) -> removals[mail.loginId] }
        write(taken.mapValues { (mail, before) -> withoutDates(mail, saved[mail], before) }.withoutNulls())
        return { giveBack(taken.filterKeys { removals[it.loginId] == removal[it] }) }
    }

    /** Drops what it holds of a removed account. */
    fun forget(loginId: String) {
        removals[loginId] = (removals[loginId] ?: 0) + 1
        drop((shown.records.keys + current.keys).filter { it.loginId == loginId }.toSet())
    }

    /** The logins anything is here of, so that forgetting one of them has something to drop. */
    internal val logins: Set<String> get() = (shown.records.keys + shown.decisions.keys).map { it.loginId }.toSet()

    /** Drops what it holds of [mails], such as mail the server no longer has. */
    fun drop(mails: Set<MessageKey>) {
        val saved = current
        if (mails.none { it in saved || it in shown.records }) return
        val kept = saved - mails
        if (kept.size < saved.size) store?.write(kept)
        shown = GroupedDates(shown.records - mails, kept)
    }

    /** The store's current content, which may no longer hold what was read before. */
    internal val current: Map<MessageKey, DateDecision> get() = store?.read() ?: shown.decisions

    /**
     * Keeps each mail's decision in [changes], or none once it says nothing. All go in at once, so
     * that the dates of thousands of records are grouped once, not once per mail. False when they could
     * not be saved: then nothing shows either, since a restart would take it back.
     */
    internal fun write(changes: Map<MessageKey, DateDecision>): Boolean {
        if (changes.isEmpty()) return true
        val next = (current + changes).filterValues { !it.isEmpty }
        val saved = store?.commit(next) != false
        if (saved) shown = GroupedDates(shown.records, next)
        return saved
    }
}

/**
 * The decision that takes every date off [mail], which was decided as [before] and had what [taken]
 * keeps. Null when it never had one. A decision lasts until the last day any of its dates named,
 * those replaced and those found too, so it does not go while a date it overrules is still ahead.
 * This one also overrules older mail, whose dates can lie years past these, so it lasts that much
 * longer. What put the mail away stays, so that its Undo still finds it.
 */
private fun MailDates.withoutDates(
    mail: MessageKey,
    before: DateDecision?,
    taken: TakenOff,
): DateDecision? {
    val had = taken.dates ?: counted[mail].orEmpty()
    val all =
        had +
            shown.records[mail]
                ?.found
                ?.dates
                .orEmpty()
    val last = lastDay(mail, all, before) ?: return null
    val silent = all.maxOf { it.day }.plus(YEARS_AHEAD, DateTimeUnit.YEAR)
    return (before ?: DateDecision(null, last)).copy(
        dates = emptyList(),
        until = maxOf(silent, last),
        removed = all.map { it.kind }.toSet(),
        takenOff = taken.takeIf { it.with.isNotEmpty() },
    )
}

internal fun <K, V : Any> Map<K, V?>.withoutNulls(): Map<K, V> =
    mapNotNull { (key, value) -> value?.let { key to it } }.toMap()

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
