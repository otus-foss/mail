package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.settings.domain.MailTemplate
import com.otusfoss.mail.core.settings.domain.named

internal const val TEMPLATE_NOT_SAVED = "Couldn't save the template."

/**
 * Why [name] cannot name the template with [id], or a new one: "" while it is blank, which shows no
 * line, or null when it can.
 */
internal fun List<MailTemplate>.nameProblem(
    name: String,
    id: String? = null,
): String? = if (name.isBlank()) "" else named(name, id)?.let { "A template named ${it.name} already exists." }
