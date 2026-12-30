package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.mail.core.messages.domain.MailSender

/**
 * What a tap in a message's details does: [onPerson] shows one of its people, [onFolders] and [onAdd]
 * open the folders sheet. Without an [onPerson] people are text, and without an [onAdd] there is no add
 * button.
 */
internal class DetailActions(
    val onFolders: () -> Unit,
    val onAdd: (() -> Unit)?,
    val onPerson: ((MailSender) -> Unit)?,
)
