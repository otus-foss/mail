package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.domain.WaitingDraftList
import com.otusfoss.mail.core.reminders.data.DeviceReminders
import com.otusfoss.mail.core.reminders.data.JmapRemindedMails
import com.otusfoss.mail.core.reminders.domain.DueReminders
import com.otusfoss.mail.core.reminders.domain.ReminderRules
import com.otusfoss.mail.core.reminders.domain.ReturnedMail
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import com.otusfoss.mail.feature.notifications.domain.NewMailChecker
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/** The reminders of every login and the check that brings their mail back. One for the process. */
class ReminderServices internal constructor(
    connections: JmapConnections,
    private val cache: MailCache,
    mailboxes: Mailboxes,
    drafts: () -> WaitingDraftList,
    stores: MailDeviceStores,
    private val host: MailPlatform,
    private val io: CoroutineContext,
) {
    internal val kept = DeviceReminders(stores.reminders, host.wakeReminders, io)

    // The drafts tell [kept] about their new ids, so they are built after it.
    private val mails by lazy { JmapRemindedMails(connections, cache, mailboxes, drafts()) }
    private val due by lazy { DueReminders(kept, ReminderRules(mails), wake = host.wakeReminders) }

    /** Brings back what is due now, each with its notification, and asks for the next check. */
    suspend fun check() = due.check { returned -> host.alerts?.let { post(it, returned) } }

    /** [checker], with the alerts of unopened reminders left to what becomes of their mail. */
    internal fun sparing(checker: NewMailChecker): NewMailChecker = ReminderSparingChecker(checker, kept, mails)

    /** The mail whose reminder has an alert the user has not opened. */
    internal suspend fun alerting(): Set<AlertedMail> = kept.load().alerting().keys

    /** Posts off the main thread, since a post waits while other alerts post or clear. */
    private suspend fun post(
        alerts: MailAlerts,
        returned: ReturnedMail,
    ) {
        val findDates = host.readBehavior().findDates
        val recorded = cache.codeLifetime(returned.reminder.mail)
        withContext(io) { alerts.show(returned, findDates, recorded) }
    }
}
