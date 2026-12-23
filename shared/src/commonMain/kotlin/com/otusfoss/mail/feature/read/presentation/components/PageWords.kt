package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.mail.read.components.MailWord
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.resources.symbol_error
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.core.designsystem.resources.symbol_key
import com.otusfoss.core.designsystem.resources.symbol_local_shipping
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.codes.presentation.components.ONE_TIME_CODE
import com.otusfoss.mail.core.codes.presentation.components.rememberCodeCopy
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.read.presentation.GrownReadLine
import com.otusfoss.mail.feature.read.presentation.InviteCardState
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.PageLine
import com.otusfoss.mail.feature.read.presentation.label

/**
 * The words of [page], at [index]: its files, its conversation's messages, the [rest] of what it is
 * about, and its images. The messages and an invitation open over the page through [grow].
 */
@Composable
internal fun pageWords(
    lines: PageLines,
    page: MailMessage,
    index: Int,
    body: PageBody,
    rest: List<PageFact>,
    relayImages: RelayImages?,
    grow: LineGrow,
): List<MailWord> {
    val copyCode = rememberCodeCopy()
    val content = (body as? PageBody.Loaded)?.content
    return listOfNotNull(
        pageFiles(lines, page, content)?.let { filesWord(lines, page, it, PageLine.Files) },
        messagesWord(lines, index, grow),
    ) + rest.map { factWord(lines, page, it, grow, copyCode) } +
        listOfNotNull(lines.look.imagesWord(page, body, relayImages))
}

private fun factWord(
    lines: PageLines,
    page: MailMessage,
    fact: PageFact,
    grow: LineGrow,
    copyCode: (SignInCode) -> Unit,
): MailWord {
    val key = fact::class
    return when (fact) {
        is PageFact.NotDelivered -> {
            MailWord(key, Res.drawable.symbol_error, "Not delivered")
        }

        is PageFact.Code -> {
            MailWord(
                key,
                Res.drawable.symbol_key,
                fact.code.shown,
                spoken = "$ONE_TIME_CODE ${fact.code.shown}",
                onClickLabel = "Copy the code",
            ) {
                copyCode(fact.code)
                lines.act.sayCopied()
            }
        }

        is PageFact.Invite -> {
            inviteWord(key, fact.card) { grow.open(GrownReadLine.Kind.Invite) }
        }

        is PageFact.Parcel -> {
            MailWord(
                key,
                Res.drawable.symbol_local_shipping,
                fact.shipment.stageLabel,
                onClickLabel = "Show the parcel's details",
            ) { lines.state.openLines.toggle(lines.parcelOwner(page), PageLine.Parcel) }
        }

        is PageFact.NoReply -> {
            MailWord(key, Res.drawable.symbol_notifications, NO_REPLY)
        }
    }
}

/** The user's answer to the invitation of [card], or what it is until there is one. */
private fun inviteWord(
    key: Any,
    card: InviteCardState,
    onOpen: () -> Unit,
): MailWord {
    val answer = card.invite.answer?.takeIf { card.answered }
    return MailWord(
        key,
        if (answer == null) Res.drawable.symbol_event else Res.drawable.symbol_check,
        answer?.label(chosen = true) ?: "Invitation",
        onClickLabel = "Show the event",
        onClick = onOpen,
    )
}
