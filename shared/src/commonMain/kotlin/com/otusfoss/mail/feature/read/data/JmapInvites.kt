package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.calendars.Calendar
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.CalendarEventType
import com.otusfoss.core.jmap.calendars.CalendarType
import com.otusfoss.core.jmap.calendars.ParseEventsMethod
import com.otusfoss.core.jmap.calendars.ParticipantIdentity
import com.otusfoss.core.jmap.calendars.ParticipantIdentityType
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.mayUse
import com.otusfoss.mail.feature.read.domain.Invite
import com.otusfoss.mail.feature.read.domain.InviteAnswer
import com.otusfoss.mail.feature.read.domain.InviteFile
import com.otusfoss.mail.feature.read.domain.Invites
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Reads and answers invitations with JMAP Calendars. The server parses the file, which is a blob of
 * the mail account, so the calendars must be in that same account; without them nothing is found.
 */
class JmapInvites(
    private val connections: JmapConnections,
    private val now: () -> Instant = { Clock.System.now() },
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : Invites {
    override suspend fun find(source: InviteFile): Invite? =
        jmapCallOr(null) {
            val account = account(source) ?: return null
            val lookup = account.lookup(source) ?: return null
            val here = zone()
            val invite = lookup.invite(now().toLocalDateTime(here), here) ?: return null
            if (invite.time.allDay) return invite
            // An invite can be answered without its day, so a server that cannot list one still shows it.
            val day = jmapCallOr(null) { account.eventsOn(invite.time.start.date, here) }
            invite.copy(day = day?.let { lookup.dayEvents(it, here) })
        }

    override suspend fun save(
        source: InviteFile,
        calendarId: String,
        answer: InviteAnswer?,
    ): Boolean =
        change(source) { accountId, lookup ->
            if (lookup.cancelled) null else lookup.saving(accountId, calendarId, answer)
        }

    override suspend fun move(
        source: InviteFile,
        calendarId: String,
    ): Boolean =
        change(source) { accountId, lookup ->
            val target = buildJsonObject { put("calendarIds", JsonObject(mapOf(calendarId to JsonPrimitive(true)))) }
            lookup.stored?.id?.let { SetMethod(CalendarEventType, accountId, update = mapOf(it to target)) }
        }

    override suspend fun remove(source: InviteFile): Boolean =
        change(source) { accountId, lookup ->
            lookup.stored?.id?.let { SetMethod(CalendarEventType, accountId, destroy = listOf(it)) }
        }

    /** Looks [source] up again and sends the [set] for it; false when there is none or it is refused. */
    private suspend fun change(
        source: InviteFile,
        set: (accountId: String, lookup: InviteLookup) -> SetMethod?,
    ): Boolean =
        jmapCallOr(false) {
            val account = account(source) ?: return false
            val method = account.lookup(source)?.let { set(account.id, it) } ?: return false
            account.connection.call(method).firstError == null
        }

    private suspend fun account(source: InviteFile): MailAccount? =
        connections
            .mailAccount(source.message.location.accountId)
            ?.takeIf { it.mayUse(JmapCapability.CALENDARS) && it.mayUse(JmapCapability.CALENDARS_PARSE) }

    /** Null when the file has no single event the user can answer or keep. */
    private suspend fun MailAccount.lookup(source: InviteFile): InviteLookup? {
        lateinit var events: JmapCall<List<CalendarEvent>>
        lateinit var calendars: JmapCall<GetResult<Calendar>>
        lateinit var identities: JmapCall<GetResult<ParticipantIdentity>>
        val response =
            connection.send {
                events = call(ParseEventsMethod(id, source.file.blobId))
                calendars = call(GetMethod(CalendarType, id))
                identities = call(GetMethod(ParticipantIdentityType, id))
            }
        val parsed = response[events].singleEvent()?.takeIf { it.method in InviteLookup.METHODS } ?: return null
        return InviteLookup(parsed, storedCopy(parsed, zone()), response[calendars].list, response[identities].list)
            .takeUnless { it.ownEvent }
    }
}

/** The series when the file also lists its changed occurrences; null when it has several events. */
private fun List<CalendarEvent>.singleEvent(): CalendarEvent? =
    takeIf { events -> events.mapNotNull { it.uid }.distinct().size == 1 }
        ?.let { events -> events.firstOrNull { it.recurrenceId == null } ?: events.first() }
