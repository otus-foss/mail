package com.otusfoss.mail.testing

import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.reminders.domain.RemindedMail
import com.otusfoss.mail.core.reminders.domain.Reminder
import kotlin.time.Instant

/** A reminder for Ada's email [emailId] due [at], set a day before. */
internal fun reminder(
    emailId: String,
    at: Instant,
    loginId: String = ADA_LOGIN.id,
): Reminder =
    Reminder(loginId, emailId, at.toEpochMilliseconds(), at.toEpochMilliseconds() - DAY_MILLIS, threadId = "t-$emailId")

internal fun remindedMail(
    sender: MailSender? = GRACE,
    inInbox: Boolean = true,
): RemindedMail = RemindedMail(sender, "Lunch", "Are you free?", listOf(ADA.address), inInbox)

private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
