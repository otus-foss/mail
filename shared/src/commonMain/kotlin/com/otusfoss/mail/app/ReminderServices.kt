package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.domain.WaitingDraftList
import com.otusfoss.mail.core.reminders.data.DeviceReminders
import com.otusfoss.mail.core.reminders.data.JmapRemindedMails
import com.otusfoss.mail.core.reminders.domain.DueReminders
import com.otusfoss.mail.core.reminders.domain.ReminderRules
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.NewMailChecker
import kotlin.coroutines.CoroutineContext

/** The reminders of every login and the check that brings their mail back. One for the process. */
class ReminderServices internal constructor(
    connections: JmapConnections,
    cache: MailCache,
    mailboxes: Mailboxes,
    drafts: () -> WaitingDraftList,
    stores: MailDeviceStores,
    host: MailPlatform,
    io: CoroutineContext,
) {
    internal val kept = DeviceReminders(stores.reminders, host.wakeReminders, io)

    // The drafts tell [kept] about their new ids, so they are built after it.
    private val mails by lazy { JmapRemindedMails(connections, cache, mailboxes, drafts()) }
    private val due by lazy { DueReminders(kept, ReminderRules(mails), wake = host.wakeReminders) }

    private val alerts = host.alerts

    /** Brings back what is due now, each with its notification, and asks for the next check. */
    suspend fun check() = due.check { alerts?.show(it) }

    /** [checker], with the alerts of unopened reminders left to what becomes of their mail. */
    internal fun sparing(checker: NewMailChecker): NewMailChecker = ReminderSparingChecker(checker, kept, mails)

    /** The mail whose reminder has an alert the user has not opened. */
    internal suspend fun alerting(): Set<AlertedMail> = kept.load().alerting().keys
}
