package com.otusfoss.mail.testing

import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.core.reminders.data.DeviceReminders
import com.otusfoss.mail.core.reminders.domain.RemindedMail
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.ReminderReason
import com.otusfoss.mail.core.reminders.domain.Reminders
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** A reminder for Ada's email [emailId] due [at], set a day before. */
internal fun reminder(
    emailId: String,
    at: Instant,
    loginId: String = ADA_LOGIN.id,
): Reminder =
    Reminder(loginId, emailId, at.toEpochMilliseconds(), at.toEpochMilliseconds() - DAY_MILLIS, threadId = "t-$emailId")

/** A reminder for Ada's sent mail [emailId], which waits a week for Ruby's reply until [at]. */
internal fun noReplyReminder(
    emailId: String,
    at: Instant,
    loginId: String = ADA_LOGIN.id,
): Reminder =
    reminder(emailId, at, loginId)
        .copy(
            threadId = "",
            reason =
                ReminderReason.NoReply(
                    "$emailId@otus.mail",
                    listOf(RUBY),
                    (at - 7.days).toEpochMilliseconds(),
                    ReplyWait.Days(7),
                ),
        )

internal val RUBY = MailSender("Ruby Stein", "ruby@example.org")

/** The reminders set in memory, which refuse new ones while [fails]. */
internal class FakeReminders : Reminders {
    private val kept = DeviceReminders(store = null)
    val set: List<Reminder> get() =
        kept.all.value
            .orEmpty()
            .values
            .toList()
    var fails = false
    var tries = 0
        private set

    override val all get() = kept.all

    override suspend fun load() = kept.load()

    override suspend fun set(reminder: Reminder) {
        tries++
        check(!fails) { "The store is full" }
        kept.set(reminder)
    }

    override suspend fun change(
        mail: MessageKey,
        edit: (Reminder) -> Reminder?,
    ) = kept.change(mail, edit)
}

internal fun remindedMail(
    sender: MailSender? = GRACE,
    inInbox: Boolean = true,
): RemindedMail = RemindedMail(sender, "Lunch", "Are you free?", listOf(ADA.address), inInbox)

private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
