package com.otusfoss.mail.app

import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.shownEmails
import com.otusfoss.mail.core.messages.presentation.MailEdits
import com.otusfoss.mail.core.messages.presentation.MessageReminders
import com.otusfoss.mail.core.messages.presentation.MoveTarget
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.drop
import com.otusfoss.mail.core.reminders.domain.isAbout
import com.otusfoss.mail.core.reminders.presentation.ReminderChoice
import com.otusfoss.mail.core.reminders.presentation.ReminderEdits
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.settings.domain.InboxContents
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.inbox.presentation.mailScope
import kotlinx.coroutines.launch

/**
 * Reminders as the lists and the open mail use them: the sheet that picks a time, [choice], and
 * what the mail that came back to the Inbox, which holds [contents], can do. They follow the
 * [edits] that file mail, and their toasts write [dates] as the user does. One per [MailStates].
 */
internal class ReminderStates(
    private val services: MailServices,
    edits: MailEdits,
    dates: () -> DateFormatter,
    private val contents: () -> InboxContents,
) {
    private val kept = services.reminders.kept

    val choice = ReminderChoice(kept, services.work, services.moveToasts.toasts, dates)

    init {
        edits.observe(ReminderEdits(kept, services.work) { contents().mailScope() })
    }

    /** Reminders for the messages [feed] shows. */
    fun of(feed: InboxFeedState): MessageReminders =
        MessageReminders(
            can = ::canRemind,
            choose = { messages, onChosen -> choice.choose(messages.flatMap { it.shownEmails }, onChosen) },
            putAway = { message -> putAway(feed, message) },
            opened = ::opened,
        )

    /** Mail nobody can come back to has no reminder: supplied, scheduled, or discarded messages. */
    private fun canRemind(message: MailMessage): Boolean {
        val role = message.location.mailboxRole
        return message.emailId.isNotEmpty() && role != MailboxRole.Scheduled && role?.isBin != true
    }

    /**
     * Drops the reminder that alone keeps [message] in the Inbox's own list, with an Undo toast. The
     * mail was archived, filed or sent before, so nothing changes on the server.
     */
    private fun putAway(
        feed: InboxFeedState,
        message: MailMessage,
    ): (() -> Unit)? {
        val inInboxList = feed.showsOwnMail && feed.mailScope == contents().mailScope()
        val reasons = if (inInboxList && !contents().holds(message.location)) returned(message) else emptyList()
        if (reasons.isEmpty()) return null
        return {
            services.work.launch { reasons.forEach { kept.drop(it.mail) } }
            services.moveToasts.moved(PUT_AWAY) { reasons.forEach { kept.set(it) } }
        }
    }

    /** The user saw why [message] came back, so its row says it no more. */
    private fun opened(message: MailMessage) {
        val unseen = returned(message).filter { it.back?.opened == false }
        if (unseen.isEmpty()) return
        services.work.launch {
            services.host.alerts?.clear(unseen.map { it.alerted })
            unseen.forEach { reminder ->
                kept.change(reminder.mail) { it.copy(back = it.back?.copy(opened = true)) }
            }
        }
    }

    /** The reminder that brought [mail] back; null when none did. */
    suspend fun returned(mail: MessageKey): Reminder? = kept.load()[mail]?.takeUnless { it.waits }

    private fun returned(message: MailMessage): List<Reminder> =
        kept.all.value
            .orEmpty()
            .values
            .filter { !it.waits && it.isAbout(message) }

    private companion object {
        /** Mail put away counts and reads like archived mail in the Undo toast. */
        val PUT_AWAY =
            MoveTarget("returned", listOf(MailboxRole.Archive.title), shortcut = MailboxRole.Archive)
    }
}

private fun InboxContents.holds(location: MailLocation): Boolean =
    location.mailboxRole?.let { it in roles } ?: ownFolders
