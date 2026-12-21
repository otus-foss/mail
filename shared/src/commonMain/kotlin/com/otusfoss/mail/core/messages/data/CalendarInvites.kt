package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.domain.isCalendarFile

/** A calendar invitation, by [isCalendarFile]. */
internal fun EmailBodyPart.isInvite(): Boolean = isCalendarFile(type.orEmpty(), name.orEmpty())

internal val EmailObject.hasInvite: Boolean
    get() = attachments.orEmpty().any { it.isInvite() }

/**
 * The server's `hasAttachment`, unless every attachment is a calendar invitation, which the row
 * marks with a calendar instead of the paperclip. Without an `attachments` list the server's answer
 * stands.
 */
internal val EmailObject.hasFile: Boolean
    get() {
        val parts = attachments.orEmpty()
        return hasAttachment && (parts.isEmpty() || parts.any { !it.isInvite() })
    }
