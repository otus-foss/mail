package com.otusfoss.mail.feature.mailsettings.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.calendars.Calendar
import com.otusfoss.core.jmap.calendars.CalendarType
import com.otusfoss.core.jmap.calendars.onSuccessSetIsDefault
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.mail.core.calendars.data.asChoice
import com.otusfoss.mail.core.calendars.data.calendarAccount
import com.otusfoss.mail.core.calendars.data.preferred
import com.otusfoss.mail.core.calendars.data.writable
import com.otusfoss.mail.feature.mailsettings.domain.DefaultCalendar
import com.otusfoss.mail.feature.mailsettings.domain.DefaultCalendars

/** The default calendar of each login's mail account over JMAP Calendars, which Otus Calendar sets too. */
class JmapDefaultCalendars(
    private val connections: JmapConnections,
) : DefaultCalendars {
    override suspend fun read(loginId: String): DefaultCalendar? =
        jmapCallOr(null) {
            val account = connections.calendarAccount(loginId) ?: return DefaultCalendar()
            account.connection
                .call(GetMethod(CalendarType, account.id))
                .list
                .defaultCalendar()
        }

    override suspend fun set(
        loginId: String,
        calendarId: String,
    ): DefaultCalendar? =
        jmapCallOr(null) {
            val account = connections.calendarAccount(loginId) ?: return null
            lateinit var calendars: JmapCall<GetResult<Calendar>>
            val response =
                account.connection.send {
                    call(SetMethod(CalendarType, account.id, extra = onSuccessSetIsDefault(calendarId)))
                    calendars = call(GetMethod(CalendarType, account.id))
                }
            // A server that cannot make it the default says nothing, so the calendars themselves tell.
            response[calendars].list.defaultCalendar()
        }

    private fun List<Calendar>.defaultCalendar(): DefaultCalendar {
        val writable = writable()
        val chosen = writable.preferred()
        return DefaultCalendar(writable.map { it.asChoice() }, chosen?.asChoice(), chosen?.isDefault == true)
    }
}
