package com.otusfoss.mail.testing

import com.otusfoss.mail.core.messages.domain.ReplyReminder
import com.otusfoss.mail.core.messages.domain.ReplyReminders

/** Reminders in memory, which refuse new ones while [fails]. */
internal class FakeReplyReminders : ReplyReminders {
    val set = mutableListOf<ReplyReminder>()
    var fails = false
    var tries = 0
        private set

    override suspend fun remind(reminder: ReplyReminder): Result<Unit> {
        tries++
        if (fails) return Result.failure(IllegalStateException("The store is full"))
        forget(reminder.accountId, reminder.emailId)
        set += reminder
        return Result.success(Unit)
    }

    override suspend fun find(
        accountId: String,
        emailId: String,
    ): ReplyReminder? = set.firstOrNull { it.accountId == accountId && it.emailId == emailId }

    override suspend fun forget(
        accountId: String,
        emailId: String,
    ) {
        set.removeAll { it.accountId == accountId && it.emailId == emailId }
    }
}
