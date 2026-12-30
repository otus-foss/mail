package com.otusfoss.mail

import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.messages.domain.UnreadReply
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** The made-up mail of the design's list frames, with the dates each frame finds in it. */
internal data class DateList(
    val now: LocalDateTime,
    val rows: List<MailMessage>,
    val dates: Map<String, MailDate>,
)

internal object DateListScene {
    /** Frame 17: Sunday, 24 January 2027, with a code, a bill, a ticket, and a renewal. */
    val dates =
        DateList(
            now = LocalDateTime(2027, 1, 24, 14, 25),
            rows =
                listOf(
                    mail("code", "Birken Bank", "Your sign-in code", "2027-01-24T14:22")
                        .unread()
                        .copy(preview = "Your sign-in code is 482 913."),
                    mail("bill", "Wasserwerk Birkental", "Rechnung für Januar", "2027-01-23T08:10"),
                    mail("ticket", "Halle Zwölf", "Dein Ticket: Nachtfalter, live", "2027-01-23T07:40").withFile(),
                    mail("notes", "Ruby Stein", "Notes from Thursday", "2027-01-21T16:02").unread(),
                    mail("plan", "Lumen Music", "Your plan renews soon", "2027-01-21T09:30"),
                    mail("sale", "Papierhaus Linde", "Winter sale ends Sunday", "2027-01-20T11:00"),
                    mail("weekend", "Sam Okoro", "Weekend plans", "2027-01-19T18:45"),
                    mail("numbers", "Priya Nair", "Quarterly numbers", "2027-01-18T10:12").withFile(),
                    mail("lunch", "Jonas Weber", "Lunch on Friday?", "2027-01-17T12:00"),
                    mail("minutes", "Verein Birkental", "Board minutes", "2027-01-15T19:00"),
                ),
            dates =
                mapOf(
                    "bill" to DateScene.due,
                    "ticket" to event(LocalDate(2027, 3, 12)),
                    "plan" to MailDate(DateKind.Renewal, LocalDate(2027, 2, 3), source = DateSource.Booking),
                ),
        )

    /** Frame 18: Thursday, 11 March 2027, with tomorrow's ticket on top. */
    val dayBefore =
        DateList(
            now = LocalDateTime(2027, 3, 11, 10, 0),
            rows =
                listOf(
                    mail("ticket", "Halle Zwölf", "Dein Ticket: Nachtfalter, live", "2027-01-23T07:40")
                        .withFile()
                        .onTop(LocalDateTime(2027, 3, 12, 20, 0)),
                    mail("slides", "Ruby Stein", "Slides for the workshop", "2027-03-11T09:12").unread(),
                    mail("statement", "Birken Bank", "Kontoauszug Februar", "2027-03-10T15:00").withFile(),
                    mail("weekend", "Sam Okoro", "Re: Weekend plans", "2027-03-10T11:20"),
                    mail("photos", "Jonas Weber", "Photos from Sunday", "2027-03-09T20:00").withFile(),
                    mail("paper", "Papierhaus Linde", "New paper for spring", "2027-03-09T08:00"),
                    mail("notes", "Ruby Stein", "Notes from Monday", "2027-03-08T17:30").unread(),
                    mail("numbers", "Priya Nair", "Quarterly numbers", "2027-03-08T10:12"),
                    mail("minutes", "Verein Birkental", "Board minutes", "2027-03-04T19:00"),
                ),
            dates = mapOf("ticket" to event(LocalDate(2027, 3, 12), LocalTime(20, 0))),
        )

    /** Today's ticket with a time and tomorrow's without one, both on top. */
    val twoTickets =
        DateList(
            now = dayBefore.now,
            rows =
                listOf(
                    mail("workshop", "West Gallery", "Your ticket for the colour workshop", "2027-03-08T17:31")
                        .onTop(LocalDateTime(2027, 3, 11, 14, 30)),
                    mail("studio", "Ruby Stein", "Studio access for the hanging", "2027-03-07T09:00")
                        .unread()
                        .onTop(LocalDateTime(2027, 3, 12, 0, 0), wholeDay = true),
                ) + dayBefore.rows.drop(1),
            dates =
                mapOf(
                    "workshop" to event(LocalDate(2027, 3, 11), LocalTime(14, 30)),
                    "studio" to event(LocalDate(2027, 3, 12)),
                ),
        )

    /** A ticket and two new replies on top, as one group over the mail as it arrived. */
    val repliesOnTop =
        DateList(
            now = dayBefore.now,
            rows =
                listOf(
                    dayBefore.rows.first(),
                    mail("approval", "Martin Keller", "Afterlight print approval", "2027-03-11T08:42")
                        .unread()
                        .replied("2027-03-11T08:42"),
                    mail("studio", "Priya Nair", "Re: Studio access for the hanging", "2027-03-09T18:05")
                        .unread()
                        .replied("2027-03-09T18:05"),
                ) + dayBefore.rows.drop(1).take(4),
            dates = dayBefore.dates,
        )

    /** The longest pill, on a Sunday, the day before a trial ends, above a row without one. */
    val longestPill =
        DateList(
            now = LocalDateTime(2027, 1, 31, 10, 0),
            rows =
                listOf(
                    mail("trial", "Lumen Music", "Your free trial ends soon", "2027-01-29T09:30"),
                    mail("weekend", "Sam Okoro", "Weekend plans", "2027-01-28T18:45"),
                ),
            dates = mapOf("trial" to MailDate(DateKind.TrialEnd, LocalDate(2027, 2, 1), source = DateSource.Booking)),
        )

    /** Frame 23: every pill, each on the row of a mail that says when it shows, on 24 January 2027. */
    val everyPill: DateList
        get() {
            val today = LocalDate(2027, 1, 24)
            val pills =
                listOf(
                    "Bill, before" to due(LocalDate(2027, 1, 29)),
                    "Bill, the day before" to due(LocalDate(2027, 1, 25)),
                    "Bill, on the day" to due(today),
                    "Bill, after" to due(LocalDate(2027, 1, 23)),
                    "Subscription" to
                        MailDate(DateKind.Renewal, LocalDate(2027, 2, 3), source = DateSource.Booking),
                    "Trial" to MailDate(DateKind.TrialEnd, LocalDate(2027, 2, 1), source = DateSource.Booking),
                    "Renewal, on the day" to MailDate(DateKind.Renewal, today, source = DateSource.Booking),
                    "Ticket, before" to event(LocalDate(2027, 3, 12)),
                    "Ticket, the day before" to event(LocalDate(2027, 1, 25)),
                    "Ticket, on the day" to event(today),
                    "Ticket, after" to event(LocalDate(2027, 1, 23)),
                    "Bill of another year" to due(LocalDate(2028, 1, 29)),
                )
            return DateList(
                now = LocalDateTime(2027, 1, 24, 10, 0),
                rows = pills.map { (name, _) -> mail(name, "Birken Bank", name, "2027-01-22T09:00") },
                dates = pills.toMap(),
            )
        }

    private fun due(day: LocalDate) = MailDate(DateKind.Due, day, source = DateSource.Booking)

    private fun event(
        day: LocalDate,
        time: LocalTime? = null,
    ) = MailDate(DateKind.Event, day, time, source = DateSource.Booking)

    private fun MailMessage.onTop(
        at: LocalDateTime,
        wholeDay: Boolean = false,
    ) = copy(placedBy = RowPlacement(at, upcoming = true, dated = true, wholeDay = wholeDay))

    private fun MailMessage.replied(at: String): MailMessage {
        val arrived = LocalDateTime.parse(at)
        val reply = UnreadReply(sender, arrived.toInstant(TimeZone.UTC))
        return copy(placedBy = RowPlacement(arrived, reply = reply))
    }

    private fun mail(
        id: String,
        from: String,
        subject: String,
        at: String,
    ): MailMessage {
        val arrived = LocalDateTime.parse(at)
        val address = "${from.substringBefore(' ').lowercase()}@example.org"
        return MailMessage(
            id = id,
            sender = MailSender(from, address),
            subject = subject,
            body = "",
            received = ReceivedAt("${arrived.date}", "${arrived.time}"),
            location = MailLocation("Inbox", "Alex", "acc", mailboxIds = setOf("in")),
            attributes = MailAttributes(),
            emailId = id,
            arrived = arrived.toInstant(TimeZone.UTC),
        )
    }

    private fun MailMessage.unread() = copy(attributes = attributes.copy(unread = true))

    private fun MailMessage.withFile() = copy(attributes = attributes.copy(hasAttachment = true))
}
