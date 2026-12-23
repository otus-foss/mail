package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.mail.read.components.ContextLine
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.resources.symbol_key
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.codes.presentation.components.ONE_TIME_CODE
import com.otusfoss.mail.core.codes.presentation.components.rememberCodeCopy
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.components.mailHasPassed
import com.otusfoss.mail.core.messages.presentation.components.mailZone
import com.otusfoss.mail.feature.read.presentation.codeEndLabel
import kotlinx.datetime.toLocalDateTime

/**
 * The [page]'s one-time [code] with what the mail says about its end, and Copy, which leaves out its
 * spaces and keeps it out of the system's copy preview. Then "Copied" with Delete, since the message
 * has done its job. A code whose mail names a time expires while the line is on screen: it steps
 * back and offers only Delete, so it cannot be copied. One line draws every state, so a change
 * happens in place.
 */
@Composable
internal fun CodeLine(
    lines: PageLines,
    page: MailMessage,
    code: SignInCode,
) {
    val copyCode = rememberCodeCopy()
    var copied by remember(page.id) { mutableStateOf(false) }
    val end = lines.act.codeEnds.of(page, code)
    val expired = end?.let { mailHasPassed(it.expiresAt) } == true
    val done = copied && !expired
    val copy =
        UiAction("Copy") {
            copied = true
            copyCode(code)
        }
    val delete = lines.source.onDelete?.let { UiAction("Delete", onClick = it) }
    val zone = mailZone()
    val format = LocalDateFormatter.current
    val time = end?.let { format.codeEndLabel(it.lastMinute.toLocalDateTime(zone), lines.source.today, expired) }
    ContextLine(
        if (done) Res.drawable.symbol_check else Res.drawable.symbol_key,
        if (done) "Copied" else code.shown,
        detail = if (done) code.shown else time ?: ONE_TIME_CODE,
        action = if (done || expired) delete else copy,
        wholeTitle = true,
        quiet = expired,
    )
}
