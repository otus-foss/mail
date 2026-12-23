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
 * "8:00, Grace"; [dates] writes the day out for screen readers. Null while the draft has nobody.
 */
internal fun sendContext(
    people: List<MailSender>,
    at: LocalDateTime?,
    dates: DateFormatter,
): BarContext? {
    val first = people.firstOrNull() ?: return null
    val who =
        if (people.size == 1) {
            BarContext(first.shownName.substringBefore(' '), BarToken.Person(first.chipAvatar), "to ${first.shownName}")
        } else {
            groupContext(people)
        }
    return at?.let { who.sentAt(it, dates) } ?: who
}

private fun BarContext.sentAt(
    at: LocalDateTime,
    dates: DateFormatter,
): BarContext {
    val time = clockTime(at.time)
    return BarContext(
        "$time, $subtitle",
        BarToken.Date(at.month.shortName, at.day.toString()),
        "${dates.formatLongDay(at.date, withYear = true)}, $time, $description",
    )
}
