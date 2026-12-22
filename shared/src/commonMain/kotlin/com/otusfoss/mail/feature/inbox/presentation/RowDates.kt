package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.conversationDate
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.byMail
import com.otusfoss.mail.core.messages.domain.threadMailboxes
import kotlinx.datetime.LocalDate

/**
 * What rows need for their date pill: the dates [kept], the [toasts] its sheet writes to, and each
 * login's folders by id. [finds] is Find dates in mail, so that turning it redraws the rows.
 */
data class RowDates(
    val kept: MailDates,
    val toasts: ToastState,
    private val folders: Map<String, Map<String, MessageFolder>>,
    private val finds: Boolean = true,
) {
    /**
     * The date [message]'s row names on [today], the one the strip of its open mail names. A row
     * of Drafts, Scheduled, Sent, Trash, or Spam names none. It looks up this row's mail only.
     */
    fun of(
        message: MailMessage,
        today: LocalDate,
    ): DatedMail? {
        if (message.listedQuietly) return null
        val newestFirst = message.byMail(message.threadMailboxes)
        val own = folders[message.location.accountId].orEmpty()
        return conversationDate(newestFirst, own, today, kept::speaksFor) { kept[it] }
    }
}

/** Whether every email the list holds of this row is in a folder that stays quiet. */
private val MailMessage.listedQuietly: Boolean
    get() =
        conversation?.members?.all { it.mailboxRole?.staysQuiet == true }
            ?: (location.mailboxRole?.staysQuiet == true)
