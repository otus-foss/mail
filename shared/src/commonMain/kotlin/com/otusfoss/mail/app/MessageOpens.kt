package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.messages.domain.original
import com.otusfoss.mail.core.messages.domain.withContent
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.inbox.presentation.LEFT_INBOX_NOTICE
import com.otusfoss.mail.feature.inbox.presentation.openListing
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import kotlinx.coroutines.flow.filterNotNull

/**
 * Opens the message a tapped notification names on the Inbox: once the Inbox's feed has the row
 * that lists it, [MailRequests.row] asks the Inbox to open that row. When the chosen scope hides
 * the message's account, the pages show that account; filters that hide the message come off. A
 * message that left every inbox or was deleted meanwhile shows a toast instead, and an Inbox that
 * did not load says so itself. A reply request starts a reply to the very email the notification
 * names, not to a newer one of its conversation, with its full body to quote.
 */
internal class MessageOpens(
    private val states: MailStates,
) {
    private val feed get() = states.list.feed

    suspend fun open(request: MessageRequest) {
        val mail = request.mail.copy(emailId = states.arrivedAs(request.mail.emailId))
        val row = listed(mail) ?: listedUnfiltered(mail)
        if (row == null) {
            if (feed.notice == null) states.moveToasts.toasts.show(ToastMessage(LEFT_INBOX_NOTICE))
            return
        }
        if (!states.mailScope.shows(row)) states.chooseScope(MailScopeChoice.Account(mail.loginId))
        // The row may stand for a newer mail, which a reply to this one must not answer.
        val answered =
            if (request.reply) {
                states.list.email(mail.key) ?: row.takeIf { it.emailId == mail.emailId }
            } else {
                null
            }
        if (answered != null) {
            val message = answered.withContent(states.messageContent(answered))
            states.requests.compose(ComposeRequest.Reply(message.original(), all = false))
        } else {
            states.requests.openRow(MailPage.Inbox, row.id)
        }
    }

    // The scope a cold start restores counts only once the accounts are known.
    private suspend fun listed(mail: AlertedMail): MailMessage? =
        feed.openListing(
            mail.loginId,
            mail.emailId,
            states.list.reminders.returned(mail.key),
        ) { states.accounts.loading }

    /** The row of [mail] once the Inbox's filters are off; null when none was on or the Inbox did not load. */
    private suspend fun listedUnfiltered(mail: AlertedMail): MailMessage? {
        if (feed.showsOwnMail || feed.notice != null) return null
        states.list.pageFilters.clear(MailPage.Inbox)
        feed.query = MailQuery()
        return listed(mail)
    }
}

private val AlertedMail.key: MessageKey get() = MessageKey(loginId, emailId)

/** Opens the mail that the list on [page] is asked to find, once [feed] has loaded it. */
@Composable
internal fun SoughtMailEffect(
    states: MailStates,
    page: MailPage,
    feed: InboxFeedState,
) {
    val sought = states.requests.sought?.takeIf { it.page == page } ?: return
    LaunchedEffect(sought, feed) {
        feed
            .openListing(sought.mail.loginId, sought.mail.emailId, reminder = null) { false }
            ?.let { states.requests.openRow(page, it.id) }
        states.requests.looked(sought)
    }
}

/**
 * Shows the Inbox with [show] for each message a notification asks to open, including one asked
 * for before this composition started, and opens it there. A request that a recreated activity
 * interrupts waits for the next composition.
 */
@Composable
internal fun MessageOpenEffects(
    states: MailStates,
    show: (MailPage) -> Unit,
) {
    val opens = remember(states) { MessageOpens(states) }
    LaunchedEffect(opens) {
        states.requests.message.filterNotNull().collect { request ->
            show(MailPage.Inbox)
            opens.open(request)
            states.requests.took(request)
        }
    }
}
