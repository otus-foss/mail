package com.otusfoss.mail.app

import com.otusfoss.core.accounts.domain.AccountRepository
import com.otusfoss.core.accounts.domain.AccountStorageException
import com.otusfoss.core.accounts.domain.ownAddresses
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.reminders.data.DeviceReminders
import com.otusfoss.mail.core.reminders.domain.DueReminders
import com.otusfoss.mail.core.reminders.domain.RemindedMails
import com.otusfoss.mail.core.reminders.domain.ReminderRules
import com.otusfoss.mail.core.reminders.domain.RepliedReminders
import com.otusfoss.mail.core.reminders.domain.ReplyLookup
import com.otusfoss.mail.core.reminders.domain.ReturnedMail
import kotlin.coroutines.CoroutineContext

/** The reminders of every login and the checks that bring their mail back or drop them. One for the process. */
class ReminderServices internal constructor(
    mails: RemindedMails,
    replies: ReplyLookup,
    stores: MailDeviceStores,
    host: MailPlatform,
    io: CoroutineContext,
) {
    internal val kept = DeviceReminders(stores.reminders, host.wakeReminders, io)
    private val due = DueReminders(kept, ReminderRules(replies, mails), wake = host.wakeReminders)
    private val replied = RepliedReminders(kept, replies)

    /** Brings back what is due now, hands each to [notify], and asks for the next check. */
    suspend fun check(notify: (ReturnedMail) -> Unit) = due.check(notify)

    /** New mail arrived, so sent mail that waited for a reply may have one. */
    suspend fun mailArrived() = replied.check()
}

/**
 * The user's own addresses on every login, or null when those of [loginId] could not be read. Work
 * that runs with the app closed asks here, before any page has loaded the accounts.
 */
internal suspend fun AccountRepository.addressesWith(loginId: String): OwnAddresses? =
    try {
        accounts()
            .takeIf { all -> all.any { it.id == loginId && !it.addressesMissing } }
            ?.let { all -> OwnAddresses(all.associate { it.id to it.ownAddresses }) }
    } catch (_: AccountStorageException) {
        null
    }
