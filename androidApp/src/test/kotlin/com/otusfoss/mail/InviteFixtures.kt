package com.otusfoss.mail

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.calendars.domain.CalendarChoice
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.feature.read.domain.DayEvent
import com.otusfoss.mail.feature.read.domain.EventTime
import com.otusfoss.mail.feature.read.domain.Invite
import com.otusfoss.mail.feature.read.domain.InviteAnswer
import com.otusfoss.mail.feature.read.domain.InviteFile
import com.otusfoss.mail.feature.read.domain.InviteKind
import com.otusfoss.mail.feature.read.domain.Invites
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ReadServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime

/** Martin's invitation of Alex to a design review, on a day with a few other events. */
internal object InviteFixtures {
    private val martin = MailSender("Martin Keller", "martin@studio.example")
    private val file = MailAttachment("invite.ics", "text/calendar", 1_204, "ics")
    private val home = CalendarChoice("home", "Home", "#ff9500")
    val work = CalendarChoice("work", "Work", "#3d6fe3")
    private val exhibitions = CalendarChoice("exhibitions", "Exhibitions", "teal")

    val mail =
        ReadViewFixtures.invoice.copy(
            id = "invite",
            emailId = "invite",
            sender = martin,
            subject = "Poster design review",
            body = "Hi Alex,\n\nShall we go through the poster together before it goes to print?\n\nMartin",
            location = ReadViewFixtures.digest.location,
        )

    val invite =
        Invite(
            InviteKind.Invitation,
            "Poster design review",
            "Studio 3",
            time(14 to 0, 15 to 30),
            movedFrom = null,
            elsewhere = null,
            repeat = null,
            organizer = "Martin Keller",
            answer = null,
            stored = false,
            calendar = work,
            calendars = listOf(home, work, exhibitions),
            day =
                listOf(
                    event("Exhibition walkthrough", "West Gallery, Room 2", exhibitions, 11 to 0, 12 to 0),
                    event("Client call", place = null, work, 11 to 15, 11 to 55),
                    event("Lunch with Nina", "Bar Centrale", home, 12 to 30, 13 to 30),
                    event("Call with the print shop", place = null, work, 16 to 0, 16 to 45),
                ),
        )

    fun time(
        from: Pair<Int, Int>,
        to: Pair<Int, Int>,
        day: Int = 14,
    ) = EventTime(
        LocalDateTime(2026, 10, day, from.first, from.second),
        LocalDateTime(2026, 10, day, to.first, to.second),
    )

    private fun event(
        title: String,
        place: String?,
        calendar: CalendarChoice,
        from: Pair<Int, Int>,
        to: Pair<Int, Int>,
    ) = DayEvent(title, place, time(from, to), calendar.color)

    /** The Read view of [mail] with [invites], whose changes run in [scope]. */
    fun read(
        invites: Invites,
        scope: CoroutineScope,
        toasts: ToastState = ToastState(),
    ): ReadContext =
        ReadViewFixtures.read(listOf(mail), toasts = toasts, launch = { task -> scope.launch { task() } }) {
            loadContent =
                { flowOf(MessageContent(it.body, truncated = false, html = null, attachments = listOf(file))) }
            services =
                ReadServices(
                    services.newsletters,
                    services.headers,
                    services.edits,
                    services.person,
                    services.files,
                    services.categories,
                    services.sender,
                    invites = invites,
                )
        }
}

/** Finds [invite] and keeps what was [sent]; a change is saved while [online]. */
internal class FakeInvites(
    private val invite: Invite,
) : Invites {
    val sent = mutableListOf<String>()
    var online = true

    override suspend fun find(source: InviteFile) = invite

    override suspend fun save(
        source: InviteFile,
        calendarId: String,
        answer: InviteAnswer?,
    ) = send("$calendarId $answer")

    override suspend fun move(
        source: InviteFile,
        calendarId: String,
    ) = send("move $calendarId")

    override suspend fun remove(source: InviteFile) = send("remove")

    private fun send(what: String): Boolean {
        sent += what
        return online
    }
}

/** Finds nothing until [answer] says what there is, as while a server is slow or out of reach. */
internal class HeldInvites(
    private val answer: Deferred<Invite?>,
) : Invites {
    override suspend fun find(source: InviteFile) = answer.await()

    override suspend fun save(
        source: InviteFile,
        calendarId: String,
        answer: InviteAnswer?,
    ) = false

    override suspend fun move(
        source: InviteFile,
        calendarId: String,
    ) = false

    override suspend fun remove(source: InviteFile) = false
}
