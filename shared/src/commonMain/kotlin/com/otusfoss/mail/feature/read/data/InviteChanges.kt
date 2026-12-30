package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.calendars.CalendarEventType
import com.otusfoss.core.jmap.calendars.InvitationFile
import com.otusfoss.core.jmap.calendars.ParticipationStatus
import com.otusfoss.mail.feature.read.domain.InviteAnswer
import kotlinx.serialization.json.JsonPrimitive

/**
 * The `CalendarEvent/set` that puts the file's event in [calendarId] with [answer]: a new event, or
 * a patch of the stored one. The server sends the answer to the organizer (JMAP Calendars, section
 * 5.9). Null when there is nothing to change, as when the user is no longer invited.
 */
internal fun InvitationFile.set(
    accountId: String,
    calendarId: String,
    answer: InviteAnswer?,
): SetMethod? {
    val event = saving(calendarId, answer?.status).ifEmpty { return null }
    val arguments = mapOf("sendSchedulingMessages" to JsonPrimitive(answer != null))
    val id = stored?.id
    return if (id == null) {
        SetMethod(CalendarEventType, accountId, create = mapOf(CREATION to event), extra = arguments)
    } else {
        SetMethod(CalendarEventType, accountId, update = mapOf(id to event), extra = arguments)
    }
}

internal val InviteAnswer.status: ParticipationStatus
    get() =
        when (this) {
            InviteAnswer.Accepted -> ParticipationStatus.Accepted
            InviteAnswer.Maybe -> ParticipationStatus.Tentative
            InviteAnswer.Declined -> ParticipationStatus.Declined
        }

private const val CREATION = "invite"
