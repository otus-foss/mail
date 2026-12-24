package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.remoteimages.domain.MessageKey

/** A date that counts, and the mail it is in, which every action on the date works on. */
data class DatedMail(
    val mail: MessageKey,
    val date: MailDate,
)
