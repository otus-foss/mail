package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.messages.data.WaitingMail
import com.otusfoss.mail.feature.inbox.data.CategorizedMailSource
import com.otusfoss.mail.feature.inbox.data.CategoryRecords
import com.otusfoss.mail.feature.inbox.data.JmapMailSource
import com.otusfoss.mail.feature.inbox.domain.MailSource

/** The lists of mail, from the server and the device's copy, sorted by category while that is on. */
internal fun mailSource(
    connections: JmapConnections,
    cache: MailCache,
    waiting: WaitingMail,
    mailboxes: Mailboxes,
    sites: ServerSites,
    categoriesOn: () -> Boolean,
): MailSource =
    CategorizedMailSource(
        JmapMailSource(connections, cache, waiting, mailboxes, sites = sites),
        cache,
        CategoryRecords(::senderCategories, categoriesOn),
    )
