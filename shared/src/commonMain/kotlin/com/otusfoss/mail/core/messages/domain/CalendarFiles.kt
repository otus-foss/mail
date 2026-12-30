package com.otusfoss.mail.core.messages.domain

import com.otusfoss.core.jmap.calendars.isCalendarFile

internal val MailAttachment.isInvite: Boolean
    get() = isCalendarFile(type, name)
