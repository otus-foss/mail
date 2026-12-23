package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.mail.read.components.MailItem
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.resources.symbol_key
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.codes.presentation.components.ONE_TIME_CODE
import com.otusfoss.mail.core.codes.presentation.components.rememberCodeCopy
import com.otusfoss.mail.core.messages.domain.MailMessage

/** The one thing [page] is opened for, on its card. */
@Composable
internal fun PageItem(
    lines: PageLines,
    page: MailMessage,
    fact: PageFact,
) {
    when (fact) {
        is PageFact.NotDelivered -> NotDeliveredItem(lines, page, fact.failed)
        is PageFact.Code -> CodeItem(lines, page, fact.code)
        is PageFact.Invite -> PageInviteItem(lines, fact.card)
        is PageFact.Parcel -> ParcelItem(lines, page, fact)
        is PageFact.NoReply -> NoReplyItem(fact.sent, lines.source.today)
    }
}

/**
 * The [page]'s one-time [code] with Copy, which leaves out its spaces and keeps it out of the
 * system's copy preview, then "Copied" with Delete, since the message has done its job. Delete is
 * missing where the message cannot go.
 */
@Composable
private fun CodeItem(
    lines: PageLines,
    page: MailMessage,
    code: SignInCode,
) {
    val copyCode = rememberCodeCopy()
    if (page.id in lines.state.copiedCodes) {
        val delete = lines.source.onDelete?.let { UiAction("Delete", onClick = it) }
        MailItem(Res.drawable.symbol_check, "Copied", detail = code.shown, action = delete)
    } else {
        val copy =
            UiAction("Copy") {
                lines.state.copiedCodes += page.id
                lines.act.copiedCodes += page
                copyCode(code)
            }
        MailItem(Res.drawable.symbol_key, code.shown, detail = ONE_TIME_CODE, action = copy)
    }
}
