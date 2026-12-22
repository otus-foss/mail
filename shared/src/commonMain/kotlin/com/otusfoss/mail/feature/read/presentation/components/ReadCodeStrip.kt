package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.resources.symbol_content_copy
import com.otusfoss.core.designsystem.resources.symbol_delete
import com.otusfoss.core.designsystem.resources.symbol_key
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.InfoStrip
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
 * The [page]'s one-time [code], copied without its spaces and kept out of the system's copy
 * preview. A code whose mail names a time expires while the strip is on screen.
 */
@Composable
internal fun CodeStrip(
    page: MailMessage,
    code: SignInCode,
    source: ReadStripSource,
) {
    val copyCode = rememberCodeCopy()
    var copied by remember(page.id) { mutableStateOf(false) }
    val zone = mailZone()
    val end = source.codeEnds.of(page, code, zone)
    val expired = end?.let { mailHasPassed(it.expiresAt) } == true
    val line =
        end?.let {
            val lastMinute = it.lastMinute.toLocalDateTime(zone)
            LocalDateFormatter.current.codeEndLabel(lastMinute, source.today, expired)
        }
    val copy: () -> Unit = {
        copied = true
        copyCode(code)
    }
    ReadCodeStrip(code, line, expired, copied, copy, source.onDelete)
}

/**
 * A one-time [code]'s strip: the code over [end], what it says about its time, with Copy. Once
 * [copied], the code goes under "Copied" with Delete, since the message has done its job. An
 * [expired] code steps back and offers only Delete, so it cannot be copied. [onDelete] is null where
 * the message cannot go. One strip draws every state, so a change happens in place.
 */
@Composable
internal fun ReadCodeStrip(
    code: SignInCode,
    end: String?,
    expired: Boolean,
    copied: Boolean,
    onCopy: () -> Unit,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val done = copied && !expired
    val delete = onDelete?.let { UiAction("Delete", Res.drawable.symbol_delete, onClick = it) }
    val copy = UiAction("Copy", Res.drawable.symbol_content_copy, onClick = onCopy)
    InfoStrip(
        icon = if (done) Res.drawable.symbol_check else Res.drawable.symbol_key,
        title = if (done) "Copied" else code.shown,
        subtitle = if (done) code.shown else end ?: ONE_TIME_CODE,
        action = if (done || expired) delete else copy,
        modifier = modifier,
        quiet = expired,
    )
}
