package com.otusfoss.mail.app

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.core.dates.presentation.dayBefore
import com.otusfoss.mail.core.mailbox.FolderAncestry
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.sharesThread
import com.otusfoss.mail.core.messages.domain.shownEmails
import com.otusfoss.mail.core.messages.presentation.MailEdits
import com.otusfoss.mail.core.messages.presentation.MessageReminders
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.drop
import com.otusfoss.mail.core.reminders.domain.isAbout
import com.otusfoss.mail.core.reminders.presentation.ReminderChoice
import com.otusfoss.mail.core.reminders.presentation.ReminderEdits
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.settings.domain.InboxContents
import com.otusfoss.mail.feature.folders.presentation.account
import com.otusfoss.mail.feature.inbox.presentation.mailScope
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.read.presentation.messageFolders
import kotlinx.coroutines.launch

/**
 * Reminders as the lists and the open mail use them: the sheet that picks a time, [choice], and
 * what became of the mail that came back. They follow the [edits] that file mail out of the Inbox,
 * which holds [contents], and their toasts write [dates] as the user does. For a mail with a
 * deadline in one of the accounts of [folders], the sheet leads with the day before. One per
 * [MailStates].
 */
internal class ReminderStates(
    private val services: MailServices,
    edits: MailEdits,
    dates: () -> DateFormatter,
    private val folders: FolderStates,
    private val contents: () -> InboxContents,
) {
    private val kept = services.reminders.kept

    // The clock's zone is Compose state, so a time on screen follows a change of zone.
    val choice =
        ReminderChoice(
            kept,
            services.work,
            services.moveToasts.toasts,
            dates,
            zone = { services.clock.deviceZone },
            putAway = { mail -> services.clearAlerts(mail.map { AlertedMail(it.loginId, it.emailId) }) },
        )

    init {
        edits.observe(ReminderEdits(kept, services.work) { contents().mailScope() })
    }

    /** Reminders for the messages of a list, whose [rows] give each as it stands now. */
    fun actions(rows: () -> List<MailMessage>) =
        MessageReminders(
            can = ::canRemind,
            choose = { messages, dayBefore, onChosen ->
                // A mail that arrives while the sheet is open can move or settle what the row's date was.
                val first =
                    dayBefore ?: { rowsDayBefore(messages.map { row -> rows().find(row::sharesThread) ?: row }) }
                choice.choose(messages.flatMap { it.shownEmails }, onChosen, first)
            },
            opened = ::opened,
            waiting = { message ->
                val all by choice.all.collectAsState()
                choice.chosen(message.shownEmails, all?.values.orEmpty())
            },
        )

    private fun rowsDayBefore(messages: List<MailMessage>) =
        services.dates.kept.dayBefore(
            messages,
            folders = { id ->
                folders.all
                    .account(id)
                    ?.messageFolders { null }
                    .orEmpty()
                    .associateBy { it.id }
            },
            today = services.clock.today,
        )

    /** Mail nobody can come back to has no reminder: supplied, scheduled, or discarded messages. */
    private fun canRemind(message: MailMessage): Boolean {
        val role = countingRole(message.location)
        return message.emailId.isNotEmpty() && role != MailboxRole.Scheduled && role?.isBin != true
    }

    /** A folder below Trash or Spam counts as that bin, so its mail never comes back. */
    private fun countingRole(location: MailLocation): MailboxRole? {
        val all =
            folders.all
                .account(location.accountId)
                ?.folders
                .orEmpty()
        val folder = all.firstOrNull { it.id == location.mailboxId }
        return folder?.let(FolderAncestry(all)::countingRole) ?: location.mailboxRole
    }

    /** The user saw why [message] came back, so its row says it no more. */
    private fun opened(message: MailMessage) {
        val unseen = returned(message).filter { it.back?.opened == false }
        if (unseen.isEmpty()) return
        services.work.launch {
            services.clearAlerts(unseen.map { it.alerted })
            unseen.forEach { reminder ->
                kept.change(reminder.mail) { it.copy(back = it.back?.copy(opened = true)) }
            }
        }
    }

    /** The reminder that brought [mail] back; null when none did. */
    suspend fun returned(mail: MessageKey): Reminder? = kept.load()[mail]?.takeUnless { it.waits }

    /** The reminders that brought [message] back. */
    fun returned(message: MailMessage): List<Reminder> =
        kept.all.value
            .orEmpty()
            .values
            .filter { !it.waits && it.isAbout(message) }
}
