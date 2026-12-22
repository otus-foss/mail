package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.domain.WaitingDraftList
import com.otusfoss.mail.core.reminders.data.DeviceReminders
import com.otusfoss.mail.core.reminders.data.JmapRemindedMails
import com.otusfoss.mail.core.reminders.domain.DueReminders
import com.otusfoss.mail.core.reminders.domain.ReminderRules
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
    private val due by lazy {
        val mails = JmapRemindedMails(connections, cache, mailboxes, drafts())
        DueReminders(kept, ReminderRules(mails), wake = host.wakeReminders)
    }

    private val alerts = host.alerts

    /** Brings back what is due now, each with its notification, and asks for the next check. */
    suspend fun check() = due.check { alerts?.show(it) }

    /** [checker] without a say in the notifications of mail that came back; see [sparing]. */
    fun spared(checker: NewMailChecker): NewMailChecker = checker.sparing { kept.load().values }
}
