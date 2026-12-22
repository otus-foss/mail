package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.dates.domain.ReadAhead
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.EMAIL_STATE
import com.otusfoss.mail.core.messages.data.createdSince
import com.otusfoss.mail.core.messages.data.emailStateNow
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** Brings each login's queues of mail to read up to date with its server. */
internal class AheadFollower(
    private val connections: JmapConnections,
    private val mailboxes: Mailboxes,
    private val states: AheadStates,
    private val reach: () -> AheadReach,
    private val clock: Clock,
) {
    /**
     * Queues what [login] has to read. When a list load has just seen the `Email` state this stands
     * at, nothing is new and nothing is asked.
     */
    suspend fun follow(
        login: JmapLogin,
        account: MailCache,
    ) {
        val saved = states.of(login.id)
        if (saved == null) {
            begin(login)
        } else {
            if (account.value(login.id, EMAIL_STATE) != saved.state) queueNew(login, saved)
            states.of(login.id)?.takeIf { it.older == null }?.let { listOlder(login, it) }
        }
    }

    /** A login read for the first time is followed from now, and its older mail listed once that is free. */
    private suspend fun begin(login: JmapLogin) {
        val mail = connections.mailAccount(login)
        val older = if (reach() == AheadReach.Everything) mail.lookBack(clock.lookBackStart()) else null
        val state = older?.state ?: mail.connection.call(emailStateNow(mail.id)).state
        // A day of margin, since the device's clock may not agree with the server's.
        val newest = (clock.now() - 1.days).toEpochMilliseconds()
        states.save(login.id, ReadAhead(state, newest, older = older?.ids))
    }

    /**
     * Queues the mail created since [saved]. When the server forgot that state, or more arrived than
     * one look back reads, it asks for what arrived since the newest mail seen instead.
     */
    private suspend fun queueNew(
        login: JmapLogin,
        saved: ReadAhead,
    ) {
        val mail = connections.mailAccount(login)
        val news =
            mail.createdSince(saved.state)?.takeIf { it.ids.size <= MAX_AHEAD_MAILS }
                ?: mail.lookBack(maxOf(Instant.fromEpochMilliseconds(saved.newest), clock.lookBackStart()))
        val queued = news.ids.toSet()
        val arrived = (news.ids + saved.arrived).distinct().take(MAX_AHEAD_MAILS)
        val older = saved.older?.filterNot { it in queued }
        states.save(login.id, saved.copy(state = news.state, arrived = arrived, older = older))
    }

    /** Lists the first pass's mail, which was put off while the network was not free. */
    private suspend fun listOlder(
        login: JmapLogin,
        saved: ReadAhead,
    ) {
        if (reach() != AheadReach.Everything) return
        val found = connections.mailAccount(login).lookBack(clock.lookBackStart())
        states.save(login.id, saved.copy(older = found.ids - saved.arrived.toSet()))
    }

    private suspend fun MailAccount.lookBack(after: Instant) = receivedSince(after, mailboxes.of(this))
}
