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
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.presentation.LEFT_INBOX_NOTICE
import com.otusfoss.mail.feature.inbox.presentation.OpenRequest
import com.otusfoss.mail.feature.inbox.presentation.reloadedListing
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import kotlinx.coroutines.flow.filterNotNull

/**
 * Opens the message a tapped notification names on the Inbox: once the Inbox's feed finds the row
 * that lists it, [MailRequests.row] asks the Inbox to open that row. When the chosen scope hides
 * the message's account, the pages show that account; filters that hide the message come off. A
 * message that left every inbox or was deleted meanwhile shows a toast instead, and an Inbox that
 * did not load says so itself. A reply request starts a reply to the message, with its full body to
 * quote, instead of opening it.
 */
internal class MessageOpens(
    private val states: MailStates,
) {
    private val feed get() = states.list.feed

    suspend fun open(request: MessageRequest) {
        val row = listed(request.mail) ?: listedUnfiltered(request.mail)
        if (row == null) {
            if (feed.notice == null) states.moveToasts.toasts.show(ToastMessage(LEFT_INBOX_NOTICE))
            return
        }
        if (!states.mailScope.shows(row)) states.chooseScope(MailScopeChoice.Account(request.mail.loginId))
        if (request.reply) {
            val message = row.withContent(states.messageContent(row))
            states.requests.compose(ComposeRequest.Reply(message.original(), all = false))
        } else {
            states.requests.row = OpenRequest(row.id) { states.requests.row = null }
        }
    }

    // The scope a cold start restores counts only once the accounts are known.
    private suspend fun listed(mail: AlertedMail): MailMessage? =
        feed.reloadedListing(mail.loginId, mail.emailId) { states.accounts.loading }

    /** The row of [mail] once the Inbox's filters are off; null when none was on or the Inbox did not load. */
    private suspend fun listedUnfiltered(mail: AlertedMail): MailMessage? {
        if (feed.showsOwnMail || feed.notice != null) return null
        states.list.pageFilters.clear(MailPage.Inbox)
        feed.query = MailQuery()
        return listed(mail)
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
