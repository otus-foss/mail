package com.otusfoss.mail.core.dates.domain

import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.mail.core.remoteimages.domain.MESSAGE_KEY_TEXT
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.StoreSpec
import com.otusfoss.mail.core.storage.TextCodec
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/**
 * What the user made of one mail's dates, on this device. [dates] are all its dates as the user left
 * them, none once removed, so a later finder changes nothing here; null leaves them as found.
 * [until] is the last day any of them named, those the user replaced too, so the decision outlasts
 * what the finder read. [putAway] is the day up to which filing the mail put its tickets away, so
 * that none until then holds its conversation on top of the Inbox. [savedForLater] is that day for
 * a save to Read later, kept apart, since taking the mail out again ends only that one. [events] are
 * the dates whose event this device saved or found in the calendar. [removed] are the kinds of the
 * dates the user took off, which go on speaking for older mail after a later finder no longer reads
 * them here. [takenOff] is what a move that still waits for the server took off, to give it back when
 * the server refuses it, also after a restart.
 */
@Serializable
data class DateDecision(
    val dates: List<MailDate>?,
    val until: LocalDate,
    val putAway: LocalDate? = null,
    val events: List<SavedDate> = emptyList(),
    val removed: Set<DateKind> = emptySet(),
    val savedForLater: LocalDate? = null,
    val takenOff: TakenOff? = null,
) {
    /** The day up to which the mail's tickets are put away, however that came about. */
    val awayUntil: LocalDate? get() = listOfNotNull(putAway, savedForLater).maxOrNull()

    /** Whether it says nothing, so that there is nothing to keep. */
    val isEmpty: Boolean get() = dates == null && awayUntil == null && events.isEmpty()
}

/**
 * The [dates], the [removed] kinds and the [until] of a [DateDecision] from before its dates were taken
 * off. The mails [with] the conversation were on their way to Trash or Spam then; none when the user
 * removed the dates themselves.
 */
@Serializable
data class TakenOff(
    val dates: List<MailDate>?,
    val removed: Set<DateKind> = emptySet(),
    val until: LocalDate? = null,
    val with: Set<String> = emptySet(),
)

/** What there is to give back once the dates are taken off, [with] the mail that goes; also without a decision. */
internal fun DateDecision?.takenOff(with: Set<String>): TakenOff =
    TakenOff(this?.dates, this?.removed.orEmpty(), this?.until, with)

/** This decision with the dates it had before [taken]. */
internal fun DateDecision.givenBack(taken: TakenOff): DateDecision =
    copy(dates = taken.dates, removed = taken.removed, until = taken.until ?: until, takenOff = null)

/** What put a ticket away, each with a day of its own, so that taking one back leaves the other. */
internal enum class AwayBy {
    Filing,
    ReadLater,
    ;

    fun day(decision: DateDecision): LocalDate? = if (this == Filing) decision.putAway else decision.savedForLater

    fun set(
        decision: DateDecision,
        day: LocalDate?,
    ): DateDecision = if (this == Filing) decision.copy(putAway = day) else decision.copy(savedForLater = day)
}

/**
 * The event [uid] that holds a mail's [date], which is as it was when the two last agreed. [zone]
 * is the event's time zone, which a time without an offset is of, also on a device that has since
 * left it. [written] tells that this device added the event, from the sheet or the card, and did not
 * only find it, and [eventId] the server's id of the event it added, where known. An event that is
 * [apart] is known to start elsewhere than the mail's date, which then does not count as in the
 * calendar. [date] has the uid of the calendar file that named the event, also one of another mail,
 * so that it is still known as a file's once that mail is gone.
 */
@Serializable
data class SavedDate(
    val uid: String,
    val date: MailDate,
    val zone: String? = null,
    val written: Boolean = false,
    val apart: Boolean = false,
    val eventId: String? = null,
)

/** Each mail's [DateDecision], written at once, since a lost correction brings a wrong date back. */
object MailDateStore : StoreSpec<MessageKey, DateDecision>(
    "mail_dates",
    MESSAGE_KEY_TEXT,
    TextCodec.json(DateDecision.serializer(), JmapJson),
    commit = true,
)
