package com.otusfoss.mail.app

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.otusfoss.core.designsystem.mail.read.components.MailLine
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.lastMoment
import com.otusfoss.mail.core.messages.domain.lastReceived
import com.otusfoss.mail.core.messages.domain.listing
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.domain.threadKey
import com.otusfoss.mail.core.messages.domain.within
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import com.otusfoss.mail.core.messages.presentation.shortLabel
import com.otusfoss.mail.feature.contacts.domain.ContactAddress
import com.otusfoss.mail.feature.contacts.presentation.components.PersonContactSheet
import com.otusfoss.mail.feature.contacts.presentation.components.PersonRecentMail
import com.otusfoss.mail.feature.contacts.presentation.components.PersonSheetNavigation
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.read.presentation.components.PersonSheet

/**
 * The Read view's sheet for a person a message on [page] names: writing to them, their card or ways
 * to save the address, and their mail. Pages it opens lead back to the message.
 */
internal fun personSheet(
    states: MailStates,
    feed: InboxFeedState,
    navigation: MailNavigation,
    page: MailPage,
): PersonSheet =
    PersonSheet { person, onDismiss ->
        val contacts = states.contacts.cards
        LaunchedEffect(Unit) { if (contacts.snapshot == null) contacts.refresh() }
        val leave = { to: MailPage ->
            onDismiss()
            navigation.go(to)
        }
        val inbox = states.list.feed
        val mails =
            remember(feed.messages, inbox.messages, states.mailScope, person) {
                (feed.messages + inbox.messages).within(states.mailScope).newestFrom(person.address)
            }
        val dates = LocalDateFormatter.current
        val today = states.reading.today
        PersonContactSheet(
            ContactAddress(person.name, person.address),
            person.chipAvatar,
            contacts,
            PersonRecentMail(
                mails.map {
                    MailLine(
                        it.subject.ifBlank { "No subject" },
                        preview = null,
                        dates.shortLabel(it.lastReceived, today),
                    )
                },
                onOpen = { index ->
                    onDismiss()
                    states.show(mails[index], feed, page)
                },
                onAll = { leave(MailPage.PersonMail(person.name, person.address, page)) },
            ),
            PersonSheetNavigation(
                onWrite = { leave(MailPage.Compose(ComposeRequest.New(to = listOf(person)), parent = page)) },
                onNew = { leave(MailPage.ContactEditor(parent = page)) },
                onOpen = { leave(MailPage.Contact(it, page)) },
            ),
            onDismiss,
        )
    }

/** The newest conversations [address] wrote in, without drafts and what is in Trash or Spam. */
internal fun List<MailMessage>.newestFrom(address: String): List<MailMessage> {
    val key = EmailAddressKey(address)
    return filterNot { it.attributes.draft || it.location.mailboxRole?.isBin == true }
        .filter { mail ->
            (listOf(mail.sender) + mail.conversation?.senders.orEmpty()).any {
                EmailAddressKey(it.address) ==
                    key
            }
        }.distinctBy { it.threadKey }
        .sortedByDescending { it.lastMoment }
        .take(RECENT_SHOWN)
}

/** Opens [mail] in the list on [page] while its [feed] holds it, else in the Inbox. */
private fun MailStates.show(
    mail: MailMessage,
    feed: InboxFeedState,
    page: MailPage,
) {
    if (feed.messages.any { it.id == mail.id }) {
        requests.openRow(page, mail.id)
    } else {
        requests.openMessage(mail.location.accountId, mail.emailId)
    }
}

/**
 * Opens the email [emailId] that "More from" lists under [from]: in the list on [page] while its
 * [feed] holds it, else in the Inbox while that does, else on the sender's page, which lists mail
 * from every folder, such as the Archive.
 */
internal fun MailStates.openSenderMail(
    from: MailMessage,
    emailId: String,
    feed: InboxFeedState,
    page: MailPage,
    navigation: MailNavigation,
) {
    val login = from.location.accountId
    val row = feed.messages.listing(login, emailId)
    when {
        row != null -> {
            requests.openRow(page, row.id)
        }

        list.feed.messages.listing(login, emailId) != null -> {
            requests.openMessage(login, emailId)
        }

        else -> {
            val all = MailPage.PersonMail(from.sender.shownName, from.sender.address, page)
            list.pageFilters.forget(all)
            requests.openListed(all, AlertedMail(login, emailId))
            navigation.go(all)
        }
    }
}

private const val RECENT_SHOWN = 3
