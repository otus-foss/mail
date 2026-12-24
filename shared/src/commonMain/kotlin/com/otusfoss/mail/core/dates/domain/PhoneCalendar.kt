package com.otusfoss.mail.core.dates.domain

/** The phone's own calendar app, for a login without a calendar to write to. */
interface PhoneCalendar {
    /** Whether an app on this phone takes a new event. */
    fun canOpen(): Boolean

    /** Opens it on a new event with [title] at [span], for the user to save there; false when it did not open. */
    fun open(
        title: String,
        span: DateSpan,
    ): Boolean
}
