package com.otusfoss.mail.core.calendars.data

import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.calendars.Calendar
import com.otusfoss.core.jmap.calendars.CalendarOrder
import com.otusfoss.mail.core.calendars.domain.CalendarChoice
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.mayUse

/** The mail account of the saved login [loginId] if it has calendars; null too once the login was removed. */
internal suspend fun JmapConnections.calendarAccount(loginId: String): MailAccount? =
    mailAccount(loginId)?.takeIf { it.mayUse(JmapCapability.CALENDARS) }

/** The calendars an event can go to, in their order. An event belongs to its organizer, so it takes the full right. */
internal fun List<Calendar>.writable(): List<Calendar> = filter { it.myRights.mayWriteAll }.sortedWith(CalendarOrder)

/** Where an event goes when nothing else decides: the default calendar, else the first. */
internal fun List<Calendar>.preferred(): Calendar? = firstOrNull { it.isDefault } ?: firstOrNull()

internal fun Calendar.asChoice(): CalendarChoice = CalendarChoice(id, name, color)
