package com.otusfoss.mail.core.codes.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.codes.presentation.CodeEnds
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.components.mailHasPassed
import com.otusfoss.mail.core.messages.presentation.components.mailZone

/** Whether a list still offers [code] in [message] to copy. Recomposes only when that changes. */
@Composable
internal fun CodeEnds.offers(
    message: MailMessage,
    code: SignInCode,
): Boolean = offeredUntil(message, code, mailZone())?.let { !mailHasPassed(it) } ?: true
