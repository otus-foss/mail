package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.mail.read.components.MailWord
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_error
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.codes.presentation.components.rememberCodeCopy
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.read.presentation.InviteDates
import com.otusfoss.mail.feature.read.presentation.OpenPart
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.toggle

/**
 * The words of [page], at [index]: its files, its conversation's messages, the [rest] of what it is
 * about, and its images.
 */
@Composable
internal fun pageWords(
    lines: PageLines,
    page: MailMessage,
    index: Int,
    body: PageBody,
    rest: List<PageFact>,
): List<MailWord> {
    val copyCode = rememberCodeCopy()
    val dates = LocalDateFormatter.current
    val content = (body as? PageBody.Loaded)?.content
    return listOfNotNull(
        pageFiles(lines, page, content)?.let { filesWord(lines, page, it) },
        messagesWord(lines, page, index),
    ) + rest.map { factWord(lines, page, it, copyCode, dates) } +
        listOfNotNull(lines.look.imagesWord(page, body, lines.act.found.images[page.id]))
}

private fun factWord(
    lines: PageLines,
    page: MailMessage,
    fact: PageFact,
    copyCode: (SignInCode) -> Unit,
    dates: DateFormatter,
): MailWord {
    val key = fact::class
    return when (fact) {
        is PageFact.NotDelivered -> {
            MailWord(key, Res.drawable.symbol_error, "Not delivered")
        }

        is PageFact.Code -> {
            codeWord(fact) {
                copyCode(fact.code)
                lines.act.sayCopied()
            }
        }

        is PageFact.Invite -> {
            inviteWord(key, fact.card.invite, InviteDates(dates, lines.source.today), fact.part) {
                lines.state.toggle(page.id, OpenPart.Kind.Invite)
            }
        }

        is PageFact.Parcel -> {
            parcelWord(key, fact.shipment, dates, lines.source.today, fact.part) {
                lines.state.toggle(lines.parcelOwner(page), OpenPart.Kind.Parcel)
            }
        }

        is PageFact.NoReply -> {
            MailWord(key, Res.drawable.symbol_notifications, NO_REPLY)
        }

        is PageFact.Date -> {
            lines.state.dateWord(fact, dates)
        }
    }
}
