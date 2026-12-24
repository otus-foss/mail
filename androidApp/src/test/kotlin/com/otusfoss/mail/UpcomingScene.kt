package com.otusfoss.mail

import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.unit.LayoutDirection
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.feature.inbox.presentation.InboxStatus
import com.otusfoss.mail.feature.inbox.presentation.ListBase
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime

/** The made-up mail of the design's Upcoming frames, on Sunday, 24 January 2027. */
internal object UpcomingScene {
    private val now = LocalDateTime(2027, 1, 24, 10, 0)

    /** Frame 19: every kind of date, soonest first. */
    val coming =
        page(
            row("Wasserwerk Birkental", "Rechnung für Januar", DateKind.Due, LocalDate(2027, 1, 29)),
            row("Skizze", "Your trial ends soon", DateKind.TrialEnd, LocalDate(2027, 2, 1)),
            row("Lumen Music", "Your plan renews soon", DateKind.Renewal, LocalDate(2027, 2, 3)),
            row("Zahnarztpraxis am Ring", "Ihr Termin bei uns", DateKind.Event, LocalDate(2027, 2, 9)),
            row("Schreinerei Holm", "Re: Rechnung 1042", DateKind.Due, LocalDate(2027, 2, 12)),
            row("Nordwind Air", "Zürich to Lisbon", DateKind.Event, LocalDate(2027, 2, 19)).withFile(),
            row("Halle Zwölf", "Dein Ticket: Nachtfalter, live", DateKind.Event, LocalDate(2027, 3, 12)).withFile(),
            row("Pension Seeblick", "Ihre Buchung", DateKind.Event, LocalDate(2027, 3, 26)),
        )

    /** Long names and subjects beside the longest words, one row unread. */
    val long =
        page(
            row(
                "Genossenschaft Wasserversorgung Birkental und Umgebung",
                "Ihre Jahresrechnung für Wasser, Abwasser und Kehricht 2027",
                DateKind.Due,
                LocalDate(2027, 1, 25),
            ).unread(),
            row(
                "Skizze Studio für Gestaltung und Zusammenarbeit",
                "Your free trial of the whole studio plan is about to end",
                DateKind.TrialEnd,
                LocalDate(2028, 2, 1),
            ).withFile(),
            row("Lumen Music", "Your plan renews soon", DateKind.Renewal, LocalDate(2027, 1, 24)),
            row("Halle Zwölf", "Dein Ticket: Nachtfalter, live", DateKind.Event, LocalDate(2027, 1, 25)),
        )

    /** Read on 22 December: only a day in the new year six months or more ahead names its year. */
    val turnOfYear =
        page(
            row("Wasserwerk Birkental", "Rechnung für Januar", DateKind.Due, LocalDate(2027, 1, 29)),
            row("Skizze", "Your trial ends soon", DateKind.TrialEnd, LocalDate(2027, 2, 1)),
            row("Pension Seeblick", "Ihre Buchung", DateKind.Event, LocalDate(2027, 6, 21)),
            row("Lumen Music", "Your plan renews soon", DateKind.Renewal, LocalDate(2027, 12, 20)),
        ).copy(now = LocalDateTime(2026, 12, 22, 10, 0))

    /** [long] with a parcel to track on the row that names a year. */
    val longWithParcel =
        long.copy(
            rows =
                long.rows.map { row ->
                    if (row.placedBy?.at?.year == 2028) row.asParcel() else row
                },
        )

    val empty = DateList(now, rows = emptyList(), dates = emptyMap())

    private fun page(vararg rows: MailMessage) = DateList(now, rows.toList(), dates = emptyMap())

    private fun row(
        from: String,
        subject: String,
        kind: DateKind,
        day: LocalDate,
    ): MailMessage {
        val date = MailDate(kind, day, source = DateSource.Booking)
        val address = "${from.substringBefore(' ').lowercase()}@example.org"
        return MailMessage(
            id = from,
            sender = MailSender(from, address),
            subject = subject,
            body = "",
            received = ReceivedAt("2027-01-20", "09:00"),
            location = MailLocation("Inbox", "Alex", "acc", mailboxIds = setOf("in")),
            attributes = MailAttributes(),
            emailId = from,
            placedBy = RowPlacement(day.atTime(0, 0), upcoming = true, shows = date),
        )
    }

    private fun MailMessage.unread() = copy(attributes = attributes.copy(unread = true))

    private fun MailMessage.asParcel() =
        copy(
            sender = MailSender("Die Schweizerische Post", "pakete@post.ch", brandDomain = "post.ch"),
            preview = "Sendungsnummer: 99.35.123456.12345678. Ihre Post",
        )

    private fun MailMessage.withFile() = copy(attributes = attributes.copy(hasAttachment = true))
}

/** Shows [list] as the Upcoming page of a connected account, with the user's pills, of which it keeps two. */
internal fun AndroidComposeTestRule<*, MainActivity>.showUpcoming(
    list: DateList = UpcomingScene.coming,
    base: ThemeBase = ThemeBase.Otus,
    direction: LayoutDirection = LayoutDirection.Ltr,
    actions: MessageActions? = ReadViewFixtures.actions(),
) = showDateList(
    list,
    base,
    direction,
    status = InboxStatus(connected = true),
    actions = actions,
) { upcomingPage() }

private fun InboxContextBuilder.upcomingPage() {
    val page = ListBase.upcoming(InboxPill.Filter.entries)
    title = page.title
    emptyTitle = page.emptyTitle
    emptyHint = page.emptyHint
    emptyIcon = page.emptyIcon
    pills = page.pills
    searchPrompt = page.searchPrompt
    filterOptions = filterOptions.copy(kind = page.kind, folders = false)
}
