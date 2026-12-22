package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.mail.core.dates.domain.conversationDate
import com.otusfoss.mail.core.messages.domain.MORNING
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.byMail
import com.otusfoss.mail.core.messages.domain.threadMailboxes
import com.otusfoss.mail.core.messages.presentation.components.ReadyTime
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atTime
import kotlinx.datetime.minus

/**
 * The day before the deadline that the one mail in [messages] names on [today], at the hour of the
 * other mornings: the date its row and its strip name. Null for several mails, which share no date,
 * and for a mail that names no deadline, such as a ticket. [folders] are an account's folders by id.
 */
fun MailDates.dayBefore(
    messages: List<MailMessage>,
    folders: (accountId: String) -> Map<String, MessageFolder>,
    today: LocalDate,
): ReadyTime? {
    val message = messages.singleOrNull() ?: return null
    val newestFirst = message.byMail(message.threadMailboxes)
    val own = folders(message.location.accountId)
    return conversationDate(newestFirst, own, today, ::speaksFor) { this[it] }
        ?.date
        ?.takeIf { it.kind.isDeadline }
        ?.let {
            ReadyTime(
                "The day before",
                Res.drawable.symbol_event,
                it.day.minus(DatePeriod(days = 1)).atTime(MORNING),
            )
        }
}
