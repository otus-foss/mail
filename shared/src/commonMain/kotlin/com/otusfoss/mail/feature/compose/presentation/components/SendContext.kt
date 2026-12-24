package com.otusfoss.mail.feature.compose.presentation.components

import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.clockTime
import com.otusfoss.core.dateformat.formatLongDay
import com.otusfoss.core.dateformat.shortName
import com.otusfoss.core.designsystem.shared.actionbar.components.BarContext
import com.otusfoss.core.designsystem.shared.actionbar.components.BarToken
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import com.otusfoss.mail.core.messages.presentation.components.groupContext
import kotlinx.datetime.LocalDateTime

/**
 * Who Send writes to, shown under it: "Grace" with her avatar, or the first two of [people] and how
 * many there are. A mail that waits until [at] shows that day in place of the avatars, and
 * "8:00, Grace"; [dates] writes the day out for screen readers. Null while the draft has neither.
 */
internal fun sendContext(
    people: List<MailSender>,
    at: LocalDateTime?,
    dates: DateFormatter,
): BarContext? {
    val first = people.firstOrNull() ?: return at?.let { timeContext(it, dates) }
    val who =
        if (people.size == 1) {
            BarContext(first.shownName.substringBefore(' '), BarToken.Person(first.chipAvatar), "to ${first.shownName}")
        } else {
            groupContext(people)
        }
    return at?.let { timeContext(it, dates, who) } ?: who
}

/** The day and time of [at], and [who] the mail goes to once it has anyone. */
private fun timeContext(
    at: LocalDateTime,
    dates: DateFormatter,
    who: BarContext? = null,
): BarContext {
    val time = clockTime(at.time)
    return BarContext(
        listOfNotNull(time, who?.subtitle).joinToString(),
        BarToken.Date(at.month.shortName, at.day.toString()),
        listOfNotNull(dates.formatLongDay(at.date, withYear = true), time, who?.description).joinToString(),
    )
}
