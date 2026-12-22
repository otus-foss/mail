package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_attach_file
import com.otusfoss.core.designsystem.resources.symbol_calendar_add_on
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.AttachmentKindName
import com.otusfoss.mail.core.messages.presentation.kind
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.ReadServices
import com.otusfoss.mail.feature.read.presentation.ReadSheet
import com.otusfoss.mail.feature.read.presentation.ReadState
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** The PDF that is an event's ticket, or that the mail holding its date may still turn out to have one. */
internal sealed interface Ticket {
    /** The mail's files are on their way, so the strip waits with its button rather than swap it. */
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
 * Loads the mail that holds [dated] once a ticket could be in it, since the user may not have turned
 * to that page of the conversation.
 */
@Composable
internal fun LoadTicketMail(
    state: ReadState,
    actions: ReadStripActions,
    dated: DatedMail,
    today: LocalDate,
) {
    val message = state.mailOf(dated).takeIf { mayHaveTicket(actions.services, dated, today) }
    LaunchedEffect(message?.id) { message?.let { state.bodies.load(it, actions.loadContent) } }
}

/**
 * The one button of the strip of [dated]: Open ticket once there is one, which opens its file as a
 * tap in the files panel does, else Add to calendar for an event that can still be added.
 */
internal fun ReadState.dateStep(
    actions: ReadStripActions,
    dated: DatedMail,
    today: LocalDate,
): UiAction? =
    when (val ticket = ticket(actions.services, dated, today)) {
        is Ticket.Found -> {
            UiAction("Open ticket", Res.drawable.symbol_attach_file) {
                actions.files(ticket.message, listOf(ticket.file)).onOpen(0)
            }
        }

        Ticket.Awaited -> {
            null
        }

        null -> {
            UiAction("Add to calendar", Res.drawable.symbol_calendar_add_on) { sheet = ReadSheet.AddDate(dated) }
                .takeIf { addsFromStrip(actions.services, dated, today) }
        }
    }

/** Whether the strip of [dated] has the Add to calendar button, so that its sheet needs no row for it. */
internal fun ReadState.addsFromStrip(
    services: ReadServices,
    dated: DatedMail,
    today: LocalDate,
): Boolean =
    ticket(services, dated, today) == null &&
        !dated.date.kind.isDeadline &&
        !services.events.isSaved(dated) &&
        services.events.canAdd(dated)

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
