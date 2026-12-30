package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MailboxScope
import com.otusfoss.mail.feature.inbox.domain.InboxSearch

/**
 * Mailboxes a page can show beyond its own messages. [mailboxes] are the search's choices, and [load]
 * fetches a search's mailboxes or a folder pill's folders, or the page's own messages again when it
 * gets no scope, together with what is searched for in them, null while nothing is.
 */
class MailboxSearch(
    val mailboxes: List<MailboxScope> = emptyList(),
    val accounts: List<MailLocation>? = null,
    val load: (MailScope?, InboxSearch?) -> Unit = { _, _ -> },
)
