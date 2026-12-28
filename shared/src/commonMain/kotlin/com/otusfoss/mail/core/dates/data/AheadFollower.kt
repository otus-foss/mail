package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.dates.domain.DATE_FINDER_VERSION
import com.otusfoss.mail.core.dates.domain.ReadAhead
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.EMAIL_STATE
import com.otusfoss.mail.core.messages.data.createdSince
import com.otusfoss.mail.core.messages.data.emailStateNow
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** Brings each login's queues of mail to read up to date with its server. */
internal class AheadFollower(
    private val connections: JmapConnections,
    private val mailboxes: Mailboxes,
    private val reach: () -> AheadReach,
    private val clock: Clock,
    /** The version of the judge that is there now; null for none. */
    private val judge: () -> Int?,
) {
    /**
     * Queues what [login] has to read. When a list load has just seen the `Email` state this stands
     * at, nothing is new and nothing is asked.
     */
    suspend fun follow(
        login: JmapLogin,
        place: AheadPlace,
    ) {
        val saved = place.saved()
        if (saved == null) {
            begin(login, place)
        } else {
            if (place.account.value(login.id, EMAIL_STATE) != saved.state) queueNew(login, place, saved)
            followReaders(place, saved)
            place.saved()?.takeIf { it.older == null }?.let { listOlder(login, place, it) }
        }
    }

    /** A new finder or judge may find more in the mail of the first pass, whose bodies were never kept. */
    private suspend fun followReaders(
        place: AheadPlace,
        saved: ReadAhead,
    ) {
        val now = judge()
        if (saved.finder == DATE_FINDER_VERSION && saved.judge == now) return
        val findsMore = saved.finder != DATE_FINDER_VERSION || now != null
        place.saved()?.let {
            place.save(it.copy(finder = DATE_FINDER_VERSION, judge = now, older = it.older.takeUnless { findsMore }))
        }
    }

    /** A login read for the first time is followed from now, and its older mail listed once that is free. */
    private suspend fun begin(
        login: JmapLogin,
        place: AheadPlace,
    ) {
        val mail = connections.mailAccount(login)
        val older =
            if (reach() == AheadReach.Everything) mail.lookBack(clock.lookBackStart(), ::endWhenNotFree) else null
        val state = older?.state ?: mail.connection.call(emailStateNow(mail.id)).state
        // A day of margin, since the device's clock may not agree with the server's.
        val newest = (clock.now() - 1.days).toEpochMilliseconds()
        place.save(ReadAhead(state, newest, DATE_FINDER_VERSION, older = older?.ids, judge = judge()))
    }

    /**
     * Queues the mail created since [saved], ahead of what waits; past [MAX_QUEUED_MAILS] the ones
     * waiting longest are dropped. When the server forgot that state, or more arrived than
     * one look back reads, it asks for what arrived since the newest mail seen instead.
     */
    private suspend fun queueNew(
        login: JmapLogin,
        place: AheadPlace,
        saved: ReadAhead,
    ) {
        val mail = connections.mailAccount(login)
        val news =
            mail.createdSince(saved.state, ::endWhenOff)?.takeIf { it.ids.size <= MAX_AHEAD_MAILS }
                ?: mail.lookBack(
                    maxOf(Instant.fromEpochMilliseconds(saved.newest), clock.lookBackStart()),
                    ::endWhenOff,
                )
        val queued = news.ids.toSet()
        val arrived = (news.ids + saved.arrived).distinct().take(MAX_QUEUED_MAILS)
        val older = saved.older?.filterNot { it in queued }
        place.save(saved.copy(state = news.state, arrived = arrived, older = older))
    }

    /**
     * Lists the first pass's mail, which was put off while the network was not free. It can hold
     * mail judged as new mail meanwhile: what has a record is skipped, but one judged not worth
     * reading has its envelope asked for once more.
     */
    private suspend fun listOlder(
        login: JmapLogin,
        place: AheadPlace,
        saved: ReadAhead,
    ) {
        if (reach() != AheadReach.Everything) return
        val found = connections.mailAccount(login).lookBack(clock.lookBackStart(), ::endWhenNotFree)
        place.save(saved.copy(older = found.ids - saved.arrived.toSet()))
    }

    private suspend fun MailAccount.lookBack(
        after: Instant,
        beforePage: () -> Unit,
    ) = receivedSince(after, mailboxes.of(this), beforePage)

    /** A listing of many pages stops once nothing may be read, and the login's turn ends. */
    private fun endWhenOff() {
        if (reach() == AheadReach.Nothing) throw CancellationException("Reading ahead is off")
    }

    /** The first pass is for a free network alone, also between the pages of its listing. */
    private fun endWhenNotFree() {
        if (reach() != AheadReach.Everything) throw CancellationException("The network is not free")
    }
}

/** How many new mails wait to be read at most, over all the looks back that found them. */
internal const val MAX_QUEUED_MAILS = 2_000
