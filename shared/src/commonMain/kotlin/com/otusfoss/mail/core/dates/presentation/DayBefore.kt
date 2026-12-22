package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.mail.core.dates.domain.MailDate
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
 * The day before this date, at the hour of the other mornings. Null for no date, and for one that is
 * no deadline, such as a ticket.
 */
fun MailDate?.dayBefore(): ReadyTime? =
    this?.takeIf { it.kind.isDeadline }?.let {
        val at = it.day.minus(DatePeriod(days = 1)).atTime(MORNING)
        ReadyTime("The day before", Res.drawable.symbol_event, at)
    }

/**
 * [dayBefore] of the date the row of the one mail in [messages] names on [today]. Null for several
 * mails, which share no date. [folders] are an account's folders by id. An open mail has its strip's
 * date instead, which counts the loaded pages too.
 */
fun MailDates.dayBefore(
    messages: List<MailMessage>,
    folders: (accountId: String) -> Map<String, MessageFolder>,
    today: LocalDate,
): ReadyTime? {
    val message = messages.singleOrNull() ?: return null
    val newestFirst = message.byMail(message.threadMailboxes)
    val own = folders(message.location.accountId)
    return conversationDate(newestFirst, own, today, ::speaksFor) { this[it] }?.date.dayBefore()
}
