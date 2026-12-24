package com.otusfoss.mail.app

import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.CalendarEntry
import com.otusfoss.mail.core.dates.domain.DateCalendar
import com.otusfoss.mail.core.dates.domain.DateLookup
import com.otusfoss.mail.core.dates.domain.EventMove
import com.otusfoss.mail.core.dates.domain.EventRemoval
import com.otusfoss.mail.core.dates.domain.EventSave
import com.otusfoss.mail.core.dates.domain.MailDate

/** This calendar, with every request counted as something the user waits for. */
internal fun DateCalendar.watched(foreground: Foreground): DateCalendar {
    val calendar = this
    return object : DateCalendar {
        override suspend fun find(date: CalendarDate): DateLookup = foreground.during { calendar.find(date) }

        override suspend fun save(
            date: CalendarDate,
            entry: CalendarEntry,
        ): EventSave? = foreground.during { calendar.save(date, entry) }

        override suspend fun move(
            date: CalendarDate,
            from: MailDate,
        ): EventMove = foreground.during { calendar.move(date, from) }

        override suspend fun remove(date: CalendarDate): EventRemoval = foreground.during { calendar.remove(date) }
    }
}
