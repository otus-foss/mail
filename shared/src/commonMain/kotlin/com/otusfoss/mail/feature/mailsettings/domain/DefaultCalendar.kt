package com.otusfoss.mail.feature.mailsettings.domain

import com.otusfoss.mail.core.calendars.domain.CalendarChoice

/**
 * Where an account's new events go: [chosen] of the [calendars] it can add them to, which is null
 * without any. [isSet] says that the server names [chosen] as the default, not only that it is first.
 */
data class DefaultCalendar(
    val calendars: List<CalendarChoice> = emptyList(),
    val chosen: CalendarChoice? = null,
    val isSet: Boolean = false,
)

/** Reads and sets each account's default calendar. Null means its server could not be read. */
interface DefaultCalendars {
    suspend fun read(loginId: String): DefaultCalendar?

    /** Makes [calendarId] the default and returns what the server holds then, which may differ. */
    suspend fun set(
        loginId: String,
        calendarId: String,
    ): DefaultCalendar?
}
