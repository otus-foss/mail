package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.otusfoss.core.designsystem.mail.read.components.MailItem
import com.otusfoss.core.designsystem.mail.read.components.MailWord
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.resources.symbol_key
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.codes.presentation.components.ONE_TIME_CODE
import com.otusfoss.mail.core.codes.presentation.components.rememberCodeCopy
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.presentation.components.mailHasPassed
import com.otusfoss.mail.core.messages.presentation.components.mailZone
import com.otusfoss.mail.feature.read.presentation.codeEndLabel
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime

/** The one-time code in [content] of [page], which can expire while the page is open. */
@Composable
internal fun pageCode(
    lines: PageLines,
    page: MailMessage,
    content: MessageContent?,
): PageFact.Code? {
    val code = content?.signInCode ?: return null
    val end = lines.act.codeEnds.of(page, code)
    val expired = end?.let { mailHasPassed(it.expiresAt) } == true
    val expiredBefore = remember(page.id, code) { expired }
    val copiedBefore = page in lines.act.copiedCodes && page.id !in lines.state.copiedCodes
    return PageFact.Code(code, end, expired, settled = copiedBefore || (expired && expiredBefore))
}

/**
 * The [page]'s one-time code with what the mail says about its end, and Copy, which leaves out its
 * spaces and keeps it out of the system's copy preview. Then "Copied" with Delete, since the message
 * has done its job. A code that expires on screen steps back and offers only Delete, so it cannot be
 * copied. Delete is missing where the message cannot go.
 */
@Composable
internal fun CodeItem(
    lines: PageLines,
    page: MailMessage,
    fact: PageFact.Code,
) {
    val copyCode = rememberCodeCopy()
    val shown = fact.code.shown
    val copied = page.id in lines.state.copiedCodes && !fact.expired
    val delete = lines.source.onDelete?.let { UiAction("Delete", onClick = it) }
    val copy =
        UiAction("Copy") {
            lines.state.copiedCodes += page.id
            lines.act.copiedCodes += page
            copyCode(fact.code)
        }
    MailItem(
        if (copied) Res.drawable.symbol_check else Res.drawable.symbol_key,
        if (copied) "Copied" else shown,
        detail = if (copied) shown else fact.endLabel(lines.source.today) ?: ONE_TIME_CODE,
        action = if (copied || fact.expired) delete else copy,
        whole = true,
        quiet = fact.expired,
    )
}

/** When the code ends or ended; null when its mail does not say. */
@Composable
private fun PageFact.Code.endLabel(today: LocalDate): String? {
    val zone = mailZone()
    val format = LocalDateFormatter.current
    return end?.let { format.codeEndLabel(it.lastMinute.toLocalDateTime(zone), today, expired) }
}

/** A code in the row of words, which a tap copies while it works. */
internal fun codeWord(
    fact: PageFact.Code,
    onCopy: () -> Unit,
): MailWord {
    val key = PageFact.Code::class
    if (fact.expired) return MailWord(key, Res.drawable.symbol_key, "Code expired")
    val shown = fact.code.shown
    val spoken = "$ONE_TIME_CODE $shown"
    return MailWord(
        key,
        Res.drawable.symbol_key,
        shown,
        spoken = spoken,
        onClickLabel = "Copy the code",
        onClick = onCopy,
    )
}
