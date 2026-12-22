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
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.NewMailChecker
import kotlin.coroutines.CoroutineContext

/** The reminders of every login and the checks that bring their mail back or drop them. One for the process. */
class ReminderServices internal constructor(
    mails: () -> RemindedMails,
    replies: ReplyLookup,
    stores: MailDeviceStores,
    host: MailPlatform,
    io: CoroutineContext,
) {
    internal val kept = DeviceReminders(stores.reminders, host.wakeReminders, io)

    // The drafts tell [kept] about their new ids, so [mails], which reads them, is built after it.
    private val mails by lazy(mails)
    private val due by lazy { DueReminders(kept, ReminderRules(replies, this.mails), wake = host.wakeReminders) }
    private val replied = RepliedReminders(kept, replies)

    private val alerts = host.alerts

    /** Brings back what is due now, each with its notification, and asks for the next check. */
    suspend fun check() = due.check { alerts?.show(it) }

    /** New mail arrived, so sent mail that waited for a reply may have one, which also ends its alert. */
    suspend fun mailArrived() = replied.check { alerts?.clear(listOf(it.alerted)) }

    /** [checker], with the alerts of unopened reminders left to what becomes of their mail. */
    internal fun sparing(checker: NewMailChecker): NewMailChecker = ReminderSparingChecker(checker, kept, mails)

    /** The mail whose reminder has an alert the user has not opened. */
    internal suspend fun alerting(): Set<AlertedMail> = kept.load().alerting().keys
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
