package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.calendars.Calendar
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.EventParticipant
import com.otusfoss.core.jmap.calendars.ParticipantIdentity
import com.otusfoss.mail.core.calendars.data.isCancellation
import com.otusfoss.mail.core.calendars.data.isCancelled
import com.otusfoss.mail.core.calendars.data.isPublished
import com.otusfoss.mail.core.calendars.data.preferred
import com.otusfoss.mail.core.calendars.data.writable

/**
 * One calendar file next to what the user's calendars hold: the event [parsed] from it, the copy
 * [stored] on the server, if any, and the user's [calendars] and [identities].
 */
internal class InviteLookup(
    val parsed: CalendarEvent,
    val stored: CalendarEvent?,
    val calendars: List<Calendar>,
    val identities: List<ParticipantIdentity>,
) {
    /**
     * Whether the file is newer than the stored event (RFC 5546, section 2.1.5). A server that
     * keeps no `updated` leaves only the sequence to compare.
     */
    val brings: Boolean = stored != null && (parsed.sequence > stored.sequence || parsed.updatedAfter(stored))

    /** The event as it stands now: an older mail never takes a newer event back. */
    val current: CalendarEvent = if (stored == null || brings) parsed else stored

    /** A cancellation counts unless the event changed after it was sent. */
    val cancelled: Boolean =
        current.isCancelled ||
            (parsed.isCancellation && (stored == null || parsed.sequence >= stored.sequence))

    /** The user among the current event's participants, by the key that names them. */
    val me: Map.Entry<String, EventParticipant>? = current.mine()

    /**
     * The user's participation in the current event. A newer file of the same sequence changes
     * nothing they answered to, so it keeps the stored answer.
     */
    val participation: String? =
        (stored?.takeIf { it.sequence == current.sequence }?.mine() ?: me)?.value?.participationStatus

    /** The calendars an invitation can go to. */
    val writable: List<Calendar> = calendars.writable()

    /** Where the event is, else the account's default calendar, else the first it can go to. */
    val calendar: Calendar? =
        calendars.firstOrNull { it.id in stored?.calendarIds.orEmpty() }
            ?: writable.preferred()

    /** Whether the user is asked to answer, and not only handed an event to keep. */
    val asksForAnswer: Boolean = me != null && !parsed.isPublished

    /** Whether the user sent this themselves, so there is nothing to answer. */
    val ownEvent: Boolean =
        !parsed.isPublished && identities.any { it.calendarAddress.equals(parsed.organizer, ignoreCase = true) }

    /** Whether [participant] is the user. */
    fun isMe(participant: EventParticipant): Boolean = identities.any(participant::isSameAs)

    fun CalendarEvent.mine(): Map.Entry<String, EventParticipant>? = participants.entries.firstOrNull { isMe(it.value) }

    private fun CalendarEvent.updatedAfter(other: CalendarEvent): Boolean =
        sequence == other.sequence && other.updated.isNotEmpty() && updated > other.updated

    companion object {
        /** The iTIP methods that bring an event or call it off; the others answer one the user organizes. */
        val METHODS = setOf(null, "publish", "request", "add", "cancel")
    }
}
