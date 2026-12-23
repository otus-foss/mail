package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.namedDay
import com.otusfoss.mail.core.dates.domain.namedTime
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** What names a date on screen: its mail, and what no change of the user's alters. */
data class DateKey(
    val mail: MessageKey,
    val kind: DateKind,
    val booking: String?,
    val title: String?,
    val day: LocalDate,
    val time: LocalTime?,
)

fun DatedMail.key(): DateKey = DateKey(mail, date.kind, date.booking, date.title, date.namedDay, date.namedTime)
