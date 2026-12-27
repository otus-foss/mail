package com.otusfoss.mail.core.codes.domain

import com.otusfoss.mail.core.messages.domain.MailMessage

/** The sign-in code a list row can already tell of, from the subject and the preview. */
internal fun MailMessage.previewCode(): SignInCode? =
    findSignInCode(CodeMail(subject, listOf(preview.ifBlank { body }), fromList = hasListId))
