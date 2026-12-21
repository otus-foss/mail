package com.otusfoss.mail.core.messages.domain

/**
 * Whether a file of [type] called [name] is a calendar file: a `text/calendar` part, or a file of
 * the iCalendar type or extensions (RFC 5545, section 8.1). An iTIP part's `method=` sits in its
 * Content-Type parameters, which JMAP's `type` leaves out (RFC 8621, section 4.1.4), so the type
 * alone marks it. Some senders label the file `application/ics` or only name it, which the other
 * checks catch.
 */
internal fun isCalendarFile(
    type: String,
    name: String,
): Boolean {
    val mediaType = type.substringBefore(';').trim().lowercase()
    return mediaType in CALENDAR_TYPES || name.substringAfterLast('.', "").lowercase() in CALENDAR_EXTENSIONS
}

internal val MailAttachment.isInvite: Boolean
    get() = isCalendarFile(type, name)

private val CALENDAR_TYPES = setOf("text/calendar", "application/ics")
private val CALENDAR_EXTENSIONS = setOf("ics", "ifb")
