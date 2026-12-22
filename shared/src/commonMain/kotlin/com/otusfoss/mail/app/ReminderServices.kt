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
import kotlin.coroutines.CoroutineContext

/** The reminders of every login and the check that brings their mail back. One for the process. */
class ReminderServices internal constructor(
    connections: JmapConnections,
    cache: MailCache,
    mailboxes: Mailboxes,
    drafts: WaitingDraftList,
    stores: MailDeviceStores,
    host: MailPlatform,
    io: CoroutineContext,
) {
    internal val kept = DeviceReminders(stores.reminders, host.wakeReminders, io)

    private val due =
        DueReminders(
            kept,
            ReminderRules(JmapRemindedMails(connections, cache, mailboxes, drafts)),
            wake = host.wakeReminders,
        )

    /** Brings back what is due now, hands each to [notify], and asks for the next check. */
    suspend fun check(notify: (ReturnedMail) -> Unit) = due.check(notify)
}
