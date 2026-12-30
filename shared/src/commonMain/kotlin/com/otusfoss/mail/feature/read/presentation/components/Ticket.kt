package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.AttachmentKindName
import com.otusfoss.mail.core.messages.presentation.kind
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.ReadServices
import com.otusfoss.mail.feature.read.presentation.ReadState
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** The PDF that is an event's ticket, or that the mail holding its date may still turn out to have one. */
internal sealed interface Ticket {
    /** The mail's files are on their way, so the line waits with its button rather than swap it. */
    data object Awaited : Ticket

    class Found(
        val message: MailMessage,
        val file: MailAttachment,
    ) : Ticket
}

/**
 * The ticket of [dated] on [today]: the PDF of the mail that holds it, when that mail has exactly
 * one, other files aside. Only an event has one, from the day before it, and only where files can
 * be opened.
 */
internal fun ReadState.ticket(
    services: ReadServices,
    dated: DatedMail,
    today: LocalDate,
): Ticket? {
    if (!mayHaveTicket(services, dated, today)) return null
    val message = mailOf(dated)
    return if (message == null) Ticket.Awaited.takeUnless { loaded } else ticketIn(message)
}

/** The ticket that [message], the mail that holds the date, has or may still bring. */
private fun ReadState.ticketIn(message: MailMessage): Ticket? =
    when (val body = bodies.body(message)) {
        is PageBody.Loaded -> {
            val pdf = body.content.attachments.singleOrNull { it.kind() == AttachmentKindName.Pdf }
            pdf?.let { Ticket.Found(message, it) }
        }

        PageBody.Loading -> {
            Ticket.Awaited.takeIf { message.attributes.attachments.isNotEmpty() }
        }

        PageBody.Failed -> {
            null
        }
    }

/**
 * Loads the mail that holds the [shown] date once a ticket could be in it, since the user may not have turned
 * to that page of the conversation. A mail that lists no files is loaded too: the list names them
 * only where the server flags the mail, which RFC 8621 lets it leave off for a PDF shown inline.
 */
@Composable
internal fun LoadTicketMail(
    lines: PageLines,
    shown: PageFact.Date,
) {
    val act = lines.act
    val bodies = lines.state.bodies
    val message = lines.state.mailOf(shown.dated).takeIf { mayHaveTicket(act.services, shown.dated, shown.today) }
    LaunchedEffect(message?.id) { message?.let { bodies.load(it, act.loadContent) } }
}

private fun mayHaveTicket(
    services: ReadServices,
    dated: DatedMail,
    today: LocalDate,
): Boolean =
    services.files.downloads != null &&
        services.files.saved != null &&
        !dated.date.kind.isDeadline &&
        today >= dated.date.day.minus(DatePeriod(days = 1))

/** The mail that holds [dated]; null until the conversation's pages are loaded. */
private fun ReadState.mailOf(dated: DatedMail): MailMessage? =
    pages.firstOrNull { it.location.accountId == dated.mail.loginId && it.emailId == dated.mail.emailId }
