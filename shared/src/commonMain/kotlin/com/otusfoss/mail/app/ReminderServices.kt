package com.otusfoss.mail.app

import com.otusfoss.core.accounts.domain.AccountRepository
import com.otusfoss.core.accounts.domain.AccountStorageException
import com.otusfoss.core.accounts.domain.ownAddresses
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.reminders.data.DeviceReminders
import com.otusfoss.mail.core.reminders.domain.DueReminders
import com.otusfoss.mail.core.reminders.domain.RemindedMails
import com.otusfoss.mail.core.reminders.domain.ReminderRules
import com.otusfoss.mail.core.reminders.domain.RepliedReminders
import com.otusfoss.mail.core.reminders.domain.ReplyLookup
import com.otusfoss.mail.core.reminders.domain.ReturnedMail
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import com.otusfoss.mail.feature.notifications.domain.NewMailChecker
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/** The reminders of every login and the checks that bring their mail back or drop them. One for the process. */
class ReminderServices internal constructor(
    mails: () -> RemindedMails,
    replies: ReplyLookup,
    private val logins: suspend () -> List<String>,
    private val cache: MailCache,
    stores: MailDeviceStores,
    private val host: MailPlatform,
    private val io: CoroutineContext,
) {
    internal val kept = DeviceReminders(stores.reminders, host.wakeReminders, io)

    // The drafts tell [kept] about their new ids, so [mails], which reads them, is built after it.
    private val mails by lazy(mails)
    private val due by lazy { DueReminders(kept, ReminderRules(replies, this.mails), wake = host.wakeReminders) }
    private val replied = RepliedReminders(kept, replies)

    /** Brings back what is due now, each with its notification, and asks for the next check. */
    suspend fun check() {
        forgetRemovedLogins()
        due.check { returned -> host.alerts?.let { post(it, returned) } }
    }

    /** New mail arrived, so sent mail that waited for a reply may have one, which also ends its alert. */
    suspend fun mailArrived() =
        replied.check { reminder ->
            host.alerts?.let { withContext(io) { it.clear(listOf(reminder.alerted)) } }
        }

    /** [checker], with the alerts of unopened reminders left to what becomes of their mail. */
    internal fun sparing(checker: NewMailChecker): NewMailChecker = ReminderSparingChecker(checker, kept, mails)

    /** The mail whose reminder has an alert the user has not opened. */
    internal suspend fun alerting(): Set<AlertedMail> = kept.load().alerting().keys

    /** Drops the reminders of logins that are no longer saved, as an older version of the app leaves them. */
    private suspend fun forgetRemovedLogins() {
        // A list that cannot be read may read as empty, which says nothing about any login.
        val saved = jmapCallOr(emptyList()) { logins() }.ifEmpty { return }
        kept
            .load()
            .values
            .map { it.loginId }
            .distinct()
            .filterNot { it in saved }
            .forEach { kept.removed(it) }
    }

    /** Posts off the main thread, since a post waits while other alerts post or clear, as a clear does. */
    private suspend fun post(
        alerts: MailAlerts,
        returned: ReturnedMail,
    ) {
        val findDates = host.readBehavior().findDates
        val recorded = cache.codeLifetime(returned.reminder.mail)
        // Removing the account while the cache was read drops the reminder, and then nothing shows.
        if (kept.load()[returned.reminder.mail] != returned.reminder) return
        withContext(io) { alerts.show(returned, findDates, recorded) }
    }
}

/**
 * The user's own addresses on every login, or null when [loginId] is gone or any login's could not
 * be read, since the user may have written from one of those. Work that runs with the app closed
 * asks here, before any page has loaded the accounts.
 */
internal suspend fun AccountRepository.addressesWith(loginId: String): OwnAddresses? =
    try {
        accounts()
            .takeIf { all -> all.any { it.id == loginId } && all.none { it.addressesMissing } }
            ?.let { all -> OwnAddresses(all.associate { it.id to it.ownAddresses }) }
    } catch (_: AccountStorageException) {
        null
    }
