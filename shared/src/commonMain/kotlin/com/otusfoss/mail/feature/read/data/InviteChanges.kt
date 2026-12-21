package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.CalendarEventType
import com.otusfoss.core.jmap.jmapPatch
import com.otusfoss.mail.feature.read.domain.InviteAnswer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The `CalendarEvent/set` that puts the file's event in [calendarId] with [answer]: a new event, or
 * a patch of the stored one with what the file changed. The server sends the answer to the
 * organizer (JMAP Calendars, section 5.9). Null when there is nothing to change, as when the user
 * is no longer invited.
 */
internal fun InviteLookup.saving(
    accountId: String,
    calendarId: String,
    answer: InviteAnswer?,
): SetMethod? {
    val target = JsonObject(mapOf(calendarId to JsonPrimitive(true)))
    val arguments = mapOf("sendSchedulingMessages" to JsonPrimitive(answer != null))
    val id = stored?.id
    if (id == null) {
        val event = JsonObject(parsed.json - PARSED_ONLY + withAnswer(answer) + ("calendarIds" to target))
        return SetMethod(CalendarEventType, accountId, create = mapOf(CREATION to event), extra = arguments)
    }
    val moved = if (calendarId in stored.calendarIds) emptyMap() else mapOf("calendarIds" to target)
    val patch = (if (brings) changedProperties(stored) + withAnswer(answer) else answerPatch(answer)) + moved
    return patch.takeIf { it.isNotEmpty() }?.let {
        SetMethod(CalendarEventType, accountId, update = mapOf(id to JsonObject(it)), extra = arguments)
    }
}

/** The file's participants with the user's [answer] in them; nothing without one. */
private fun InviteLookup.withAnswer(answer: InviteAnswer?): Map<String, JsonElement> {
    val mine = parsed.mine()
    if (mine == null || answer == null) return emptyMap()
    val (key, participant) = mine
    val answered = JsonObject(participant.json + ("participationStatus" to JsonPrimitive(answer.status)))
    val everyone = parsed.json["participants"] as? JsonObject
    return mapOf("participants" to JsonObject(everyone.orEmpty() + (key to answered)))
}

/** Only the user's own status, so nobody else's answer is touched. */
private fun InviteLookup.answerPatch(answer: InviteAnswer?): JsonObject =
    jmapPatch {
        val key = me?.key
        if (answer != null && key != null) {
            set(JsonPrimitive(answer.status), "participants", key, "participationStatus")
        }
    }

/** What the file changes in the [stored] event, leaving the user's own settings, such as alerts, alone. */
private fun InviteLookup.changedProperties(stored: CalendarEvent): Map<String, JsonElement> {
    val changed = (parsed.json - PARSED_ONLY - USERS_OWN).filter { (name, value) -> stored.json[name] != value }
    val removed = CLEARABLE.filter { it in stored.json && it !in parsed.json }
    return changed + removed.associateWith { JsonNull }
}

internal val InviteAnswer.status: String
    get() =
        when (this) {
            InviteAnswer.Accepted -> "accepted"
            InviteAnswer.Maybe -> "tentative"
            InviteAnswer.Declined -> "declined"
        }

private const val CREATION = "invite"

/** What `CalendarEvent/parse` adds that `/set` refuses. */
private val PARSED_ONLY = setOf("id", "baseEventId", "calendarIds", "isDraft", "isOrigin", "method")

/** What names a stored event, or is the user's to choose, so a new version from the organizer keeps it. */
private val USERS_OWN =
    setOf(
        "@type",
        "uid",
        "created",
        "recurrenceId",
        "recurrenceIdTimeZone",
        "alerts",
        "useDefaultAlerts",
        "color",
        "keywords",
        "categories",
        "freeBusyStatus",
        "privacy",
    )

/** What an organizer can take away again, such as a place. */
private val CLEARABLE =
    setOf(
        "description",
        "locations",
        "virtualLocations",
        "links",
        "recurrenceRule",
        "recurrenceOverrides",
        "showWithoutTime",
        "status",
    )
