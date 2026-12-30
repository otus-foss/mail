package com.otusfoss.mail.testing

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.EmailChangeQueue
import com.otusfoss.mail.core.messages.data.WaitingMail
import com.otusfoss.mail.core.messages.domain.MailConversation
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.ThreadEmail
import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.feature.inbox.data.JmapMailSource
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import kotlinx.datetime.TimeZone

/**
 * A mail source over [connections] as the app builds one: its changes wait in [queue], and its
 * folders are the ones [cache] keeps.
 */
internal fun mailSource(
    connections: JmapConnections,
    cache: MailCache = InMemoryMailCache(),
    limit: Int = PAGE,
    zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    queue: EmailChangeQueue = EmailChangeQueue(connections, cache, store = null),
): JmapMailSource = JmapMailSource(connections, cache, WaitingMail(queue), Mailboxes(cache), limit, zone)

/** A mail source that reads this server, which offers [session], for the saved logins of [store], in UTC. */
internal fun FakeMailServer.source(
    store: LoginStore,
    cache: MailCache = InMemoryMailCache(),
    limit: Int = PAGE,
    queue: EmailChangeQueue? = null,
    session: String = STALWART_SESSION,
    zone: TimeZone = TimeZone.UTC,
): JmapMailSource {
    val connections = connections(store, session)
    val changes = queue ?: EmailChangeQueue(connections, cache, store = null)
    return mailSource(connections, cache, limit, { zone }, changes)
}

/** Connections to this server, which offers [session], for the saved logins of [store]. */
internal fun FakeMailServer.connections(
    store: LoginStore,
    session: String = STALWART_SESSION,
) = adaConnections(session, store, api = ::answer)

private const val PAGE = 50

/** A conversation of [members], for actions that read only who belongs to it. */
internal fun conversationOf(members: List<ThreadMember>): MailConversation =
    MailConversation(
        threadId = "t1",
        messageCount = members.size,
        last = ThreadEmail(GRACE, emptyList(), ReceivedAt("2026-10-04", "09:30")),
        senders = emptyList(),
        answered = false,
        members = members,
    )

/** The ids of the Inbox's rows once the server answered. */
internal suspend fun JmapMailSource.shown() = messages(MailScope.Inbox, MailQuery()).messages.map { it.emailId }

/** The ids of the Inbox's rows the device has. */
internal suspend fun JmapMailSource.kept() = cached(MailScope.Inbox, MailQuery()).messages.map { it.emailId }

/** The ids of the Inbox's rows with one more page. */
internal suspend fun JmapMailSource.next() = more(MailScope.Inbox, MailQuery()).messages.map { it.emailId }

internal suspend fun JmapMailSource.scrolledToTheEnd(): List<String> {
    while (true) {
        val page = more(MailScope.Inbox, MailQuery())
        if (!page.hasMore) return page.messages.map { it.emailId }
    }
}
