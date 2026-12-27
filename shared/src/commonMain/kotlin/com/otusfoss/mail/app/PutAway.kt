package com.otusfoss.mail.app

import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.mail.core.dates.presentation.DATE_NOT_SAVED
import com.otusfoss.mail.core.dates.presentation.DateEdits
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.isDated
import com.otusfoss.mail.core.messages.presentation.MailEdits
import com.otusfoss.mail.core.messages.presentation.MoveTarget
import com.otusfoss.mail.core.messages.presentation.ReadLaterChange
import com.otusfoss.mail.core.reminders.domain.Reminder
import com.otusfoss.mail.core.reminders.domain.drop
import com.otusfoss.mail.core.settings.domain.InboxContents
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.inbox.presentation.mailScope
import kotlinx.coroutines.launch

/**
 * Ends what keeps a row on the Inbox's own list besides its folder: a reminder that brought it
 * back, and a ticket that holds it on top. Filing it out of the [inbox] puts its ticket away
 * through the [edits]. A row outside what the Inbox holds, or a ticket already in the Archive, has
 * nothing to move, so Archive ends both here, with one toast and one Undo, and the mail stays in
 * its folder. One per [MailStates].
 */
internal class PutAway(
    private val services: MailServices,
    private val reminders: ReminderStates,
    edits: MailEdits,
    private val inbox: () -> InboxContents,
) {
    private val tickets = DateEdits(services.dates.kept) { services.clock.today }

    init {
        edits.observe(tickets)
    }

    /** What Archive does to [message] in [feed] instead of moving it; null when it moves as usual. */
    fun archive(
        feed: InboxFeedState,
        message: MailMessage,
    ): (() -> Unit)? {
        val inInboxList = feed.showsOwnMail && feed.mailScope == inbox().mailScope()
        // A ticket in the Archive has no folder left to file it, also when the Inbox shows that one.
        val archived = message.isDated && message.location.mailboxRole == MailboxRole.Archive
        val stays = inInboxList && (archived || !inbox().holds(message.location))
        val returned = if (stays) reminders.returned(message) else emptyList()
        val ticket = stays && message.isDated
        if (returned.isEmpty() && !ticket) return null
        return { end(message.takeIf { ticket }, returned) }
    }

    /** [change], which also puts a ticket away as it saves the mail, and brings it back as it takes it out. */
    fun readLater(change: ReadLaterChange) =
        ReadLaterChange(change.saves, change.leaves) { tickets.readLater(change.saves, change.apply) }

    private fun end(
        ticket: MailMessage?,
        returned: List<Reminder>,
    ) {
        var saved = true
        val restore = ticket?.let { tickets.putAway(it) { saved = false } }
        // The ticket stays on top, so nothing else ends and no toast says it was filed.
        if (!saved) return services.moveToasts.toasts.show(ToastMessage(DATE_NOT_SAVED))
        val kept = services.reminders.kept
        services.work.launch {
            returned.forEach { kept.drop(it.mail) }
            services.clearAlerts(returned.map { it.alerted })
        }
        services.moveToasts.moved(PUT_AWAY) {
            restore?.invoke()
            returned.forEach { kept.set(it) }
        }
    }

    private companion object {
        /** Mail put away counts and reads like archived mail in the Undo toast. */
        val PUT_AWAY =
            MoveTarget("put-away", listOf(MailboxRole.Archive.title), shortcut = MailboxRole.Archive)
    }
}

private fun InboxContents.holds(location: MailLocation): Boolean =
    location.mailboxRole?.let { it in roles } ?: ownFolders
