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
import com.otusfoss.core.jmap.calendars.InvitationFile
import com.otusfoss.core.jmap.calendars.ParseEventsMethod
import com.otusfoss.core.jmap.calendars.ParticipantIdentity
import com.otusfoss.core.jmap.calendars.ParticipantIdentityType
import com.otusfoss.core.jmap.calendars.singleEvent
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.mail.core.calendars.data.calendarAccount
import com.otusfoss.mail.core.dates.data.isOurs
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.mayUse
import com.otusfoss.mail.feature.read.domain.Invite
import com.otusfoss.mail.feature.read.domain.InviteAnswer
import com.otusfoss.mail.feature.read.domain.InviteFile
import com.otusfoss.mail.feature.read.domain.InviteKind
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
            val day = jmapCallOr(null) { account.eventsOn(invite.time.start.date, invite.time.end.date, here) }
            invite.copy(day = day?.let { lookup.dayEvents(it, here) })
        }

    override suspend fun save(
        source: InviteFile,
        calendarId: String?,
        answer: InviteAnswer?,
        seen: Invite?,
    ): Boolean =
        change(source) { accountId, lookup ->
            val target = calendarId ?: lookup.calendar?.id ?: return@change null
            val moved = seen != null && seen.time != lookup.shown.time(zone())
            lookup.file.takeUnless { it.cancelled || moved }?.set(accountId, target, answer)
        }

    override suspend fun move(
        source: InviteFile,
        calendarId: String,
    ): Boolean =
        change(source) { accountId, lookup ->
            val target = buildJsonObject { put("calendarIds", JsonObject(mapOf(calendarId to JsonPrimitive(true)))) }
            lookup.file.stored
                ?.id
                ?.let { SetMethod(CalendarEventType, accountId, update = mapOf(it to target)) }
        }

    override suspend fun remove(
        source: InviteFile,
        seen: Invite?,
    ): Boolean =
        change(source) { accountId, lookup ->
            lookup.file.stored
                // A cancellation goes while it still stands; else only an event nobody else is in.
                ?.takeIf { lookup.file.cancelled || (seen?.kind != InviteKind.Cancelled && it.isOurs) }
                ?.id
                ?.let { SetMethod(CalendarEventType, accountId, destroy = listOf(it)) }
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
            .calendarAccount(source.message.location.accountId)
            ?.takeIf { it.mayUse(JmapCapability.CALENDARS_PARSE) }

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
        val stored = storedCopy(parsed, zone()) ?: bookedCopy(source.bookings, zone())
        val mine = response[identities].list
        val file = InvitationFile(parsed.toldBy(source.message.sender.address, stored), stored, mine)
        // Whether the user sent it is read off the file itself, whoever mailed it on.
        return InviteLookup(file, response[calendars].list)
            .takeUnless { InvitationFile(parsed, stored, mine).ownEvent }
    }
}
