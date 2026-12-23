package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.otusfoss.core.designsystem.mail.read.components.ShipmentUpdate
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailingList
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.ShownFolders
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import com.otusfoss.mail.core.messages.domain.folderHint
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.tracking.domain.Shipment
import com.otusfoss.mail.feature.read.presentation.InviteCardState
import com.otusfoss.mail.feature.read.presentation.NewsletterStep
import com.otusfoss.mail.feature.read.presentation.PageBody
import kotlinx.datetime.LocalDate

/** What a mail is about, for the one line that says so. */
internal sealed interface PageFact {
    /** A one-time [code]. */
    class Code(
        val code: SignInCode,
    ) : PageFact

    /** A parcel's [shipment], and its earlier [updates] when the row groups its mails. */
    class Parcel(
        val shipment: Shipment,
        val updates: List<ShipmentUpdate>,
    ) : PageFact

    /** A calendar invitation. */
    class Invite(
        val card: InviteCardState,
    ) : PageFact

    /** A date the conversation names, as of [today]; a line on its way out keeps the day it showed. */
    class Date(
        val dated: DatedMail,
        val today: LocalDate,
    ) : PageFact

    /** A mailing list the user can leave, by its [title], or its [older] mail once they left it. */
    class Newsletter(
        val title: String,
        val left: Boolean,
        val older: Int,
        val onAction: () -> Unit,
    ) : PageFact

    /** The other [folders] a single mail is in. */
    class AlsoIn(
        val folders: ShownFolders,
    ) : PageFact
}

/**
 * The fact of [page], at [index]: a code before a parcel before an invite, on any page, else the date
 * the conversation names. A single mail without one shows its mailing list, else its other folders,
 * once its [body] is there to tell.
 */
@Composable
internal fun pageFact(
    lines: PageLines,
    page: MailMessage,
    index: Int,
    body: PageBody,
): PageFact? {
    val content = (body as? PageBody.Loaded)?.content
    val invite = pageInvite(lines, page, content)
    val parcel = pageParcel(lines, page, index, content)
    val code = content?.signInCode
    val date = pageDate(lines, page, taken = code != null || parcel != null || invite != null)
    val newsletter = pageNewsletter(lines, page, content)
    return when {
        code != null -> PageFact.Code(code)
        parcel != null -> parcel
        invite != null -> PageFact.Invite(invite)
        date != null -> date
        lines.conversation || body is PageBody.Loading -> null
        newsletter != null -> newsletter
        content?.unsubscribe != null && !lines.inJunk(page) -> null
        else -> alsoIn(lines, page)
    }
}

private fun alsoIn(
    lines: PageLines,
    page: MailMessage,
): PageFact? =
    folderHint(page.location.mailboxIds, lines.source.folders, lines.source.cameFrom)
        .takeIf { it.folders.isNotEmpty() }
        ?.let(PageFact::AlsoIn)

/** A grouped parcel's line always has its newest update, whichever of its mails is on screen. */
@Composable
private fun pageParcel(
    lines: PageLines,
    page: MailMessage,
    index: Int,
    content: MessageContent?,
): PageFact.Parcel? =
    when {
        lines.inJunk(page) -> null
        lines.grouped -> groupedParcel(lines, index, content)
        else -> content?.shipment?.let { PageFact.Parcel(it, updates = emptyList()) }
    }

@Composable
private fun groupedParcel(
    lines: PageLines,
    index: Int,
    content: MessageContent?,
): PageFact.Parcel? {
    val reported = lines.state.parcelShipments()
    val newest = reported.values.firstNotNullOfOrNull { it } ?: content?.shipment ?: return null
    return PageFact.Parcel(newest, lines.state.shipmentUpdates(reported, index, lines.source.today, lines.turnTo))
}

@Composable
private fun pageNewsletter(
    lines: PageLines,
    page: MailMessage,
    content: MessageContent?,
): PageFact.Newsletter? {
    val how = content?.unsubscribe
    if (how == null || lines.conversation || lines.inJunk(page)) return null
    return newsletter(lines, page, how, content.listName)
}

/** Null once the list is left and none of its older mail waits. */
@Composable
private fun newsletter(
    lines: PageLines,
    page: MailMessage,
    how: Unsubscribe,
    listName: String?,
): PageFact.Newsletter? {
    val act = lines.act
    val list by produceState<MailingList?>(null, page.id) { value = act.list(page) }
    val step = act.step(page, how)
    val older = list?.olderIds?.size ?: 0
    val left = step != NewsletterStep.Subscribed
    if (step == NewsletterStep.Archived || (left && older == 0)) return null
    val title = listName ?: list?.name ?: page.sender.shownName
    return PageFact.Newsletter(title, left, older) {
        when {
            // The line stays on screen while it closes, when a tap must not run its action again.
            act.step(page, how) != step -> Unit

            left -> list?.let { act.archiveOlder(page, it) }

            else -> act.unsubscribe(page, how)
        }
    }
}
