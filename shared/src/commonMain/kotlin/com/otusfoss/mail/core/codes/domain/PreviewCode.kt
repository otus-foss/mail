package com.otusfoss.mail.core.codes.domain

import com.otusfoss.mail.core.messages.domain.MailMessage

/** The sign-in code a list row can already tell of, from the subject and the preview. */
internal fun MailMessage.previewCode(): SignInCode? =
    findSignInCode(CodeMail(subject, listOf(preview.ifBlank { body })))

/** Text on either side of each code stays separate so its position remains part of the match. */
internal data class CodeTemplate(
    val subject: List<String>,
    val preview: List<String>,
)

/** The text around [code], which the message gives. */
internal fun MailMessage.codeTemplate(code: SignInCode): CodeTemplate =
    CodeTemplate(subject.aroundCode(code.value), preview.ifBlank { body }.aroundCode(code.value))

private fun String.aroundCode(code: String): List<String> =
    buildList {
        var from = 0
        for (place in codePlaces(this@aroundCode, code)) {
            add(substring(from, place.first))
            from = place.last + 1
        }
        add(substring(from))
    }
