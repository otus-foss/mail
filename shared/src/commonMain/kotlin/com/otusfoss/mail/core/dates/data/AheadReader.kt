package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.dates.domain.DATE_FINDER_VERSION
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.objects
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.UnreadRuns

/** Reads the queued mails a few at a time: from the device where it has them, else from the server. */
internal class AheadReader(
    private val connections: JmapConnections,
    private val mailboxes: Mailboxes,
    private val states: AheadStates,
    private val reach: () -> AheadReach,
    private val keep: suspend (account: MailCache, loginId: String, emails: List<EmailObject>) -> Unit,
    /** What is worth reading of a login's mail; null while its server's domain is unknown. */
    private val rulesFor: suspend (JmapLogin) -> AheadRules?,
) {
    private val unreadEnvelopes = UnreadRuns()
    private val unreadBodies = UnreadRuns()

    /** The next mails of a login's queues, new mail before what the first pass found. */
    private data class Turn(
        val ids: List<String>,
        val older: Boolean,
    )

    /** Reads the next few mails of [login]'s queues; false once there is nothing more to do now. */
    suspend fun step(
        login: JmapLogin,
        account: MailCache,
    ): Boolean {
        val turn = next(login.id) ?: return false
        val missing = readFromDevice(login.id, account, turn)
        return missing != null && (missing.isEmpty() || fetch(login, account, turn.copy(ids = missing)))
    }

    private fun next(loginId: String): Turn? =
        states.of(loginId)?.let { saved ->
            val older = saved.arrived.isEmpty()
            val ids = (if (older) saved.older.orEmpty() else saved.arrived).take(CHUNK)
            Turn(ids, older).takeIf { ids.isNotEmpty() && mayRead(older) }
        }

    private fun mayRead(older: Boolean): Boolean =
        reach().let { it == AheadReach.Everything || (!older && it == AheadReach.NewMail) }

    /**
     * Takes off the queue what has a record or a body on the device. Returns the rest, or null once
     * nothing may be read any more.
     */
    private suspend fun readFromDevice(
        loginId: String,
        account: MailCache,
        turn: Turn,
    ): List<String>? {
        val unread = turn.ids - account.readIds(loginId, turn.ids)
        val onDevice = account.objects(loginId, CacheKind.Body, EmailObject.serializer(), unread)
        if (onDevice.isNotEmpty()) keep(account, loginId, onDevice.values.toList())
        if (!mayRead(turn.older)) return null
        val missing = unread.filterNot { it in onDevice }
        states.finish(loginId, turn.ids - missing.toSet())
        return missing
    }

    /** Reads mails from the server, of which the device has neither a record nor a body. */
    private suspend fun fetch(
        login: JmapLogin,
        account: MailCache,
        turn: Turn,
    ): Boolean {
        val mail = connections.mailAccount(login)
        val wanted = worthABody(login, mail, turn.ids.take(mail.session.getBatch))
        return wanted != null &&
            wanted.chunked(BODY_BATCH).all { mayRead(turn.older) && read(mail, login.id, account, it, turn.older) }
    }

    /**
     * Asks the envelopes of [ids], and takes off the queue what holds no dates, does not read or is
     * gone. Returns the others, or null when all stay queued for later.
     */
    private suspend fun worthABody(
        login: JmapLogin,
        mail: MailAccount,
        ids: List<String>,
    ): Set<String>? {
        val rules = rulesFor(login) ?: return null
        val envelopes = mail.envelopes(mailboxes, ids, rules)
        val stay = unreadEnvelopes.keeps(login.id, ids, failed = envelopes.unreadable.size == ids.size)
        return envelopes.found
            .filterValues { it.wanted }
            .keys
            .takeUnless { stay }
            ?.also { wanted ->
                states.finish(login.id, ids - wanted, envelopes.found.values.mapNotNull { it.received })
            }
    }

    /** Reads the bodies of [ids] and keeps their records; false when they stay queued. */
    private suspend fun read(
        mail: MailAccount,
        loginId: String,
        account: MailCache,
        ids: List<String>,
        older: Boolean,
    ): Boolean {
        val bodies = mail.bodies(ids)
        if (!mayRead(older)) return false
        val emails = bodies.found.values.toList()
        keep(account, loginId, emails)
        // None read, or none of those read could be kept, points at the server or the device.
        val failed = (emails.isNotEmpty() || bodies.unreadable.isNotEmpty()) && account.readIds(loginId, ids).isEmpty()
        val stay = unreadBodies.keeps(loginId, ids, failed)
        if (!stay) states.finish(loginId, ids)
        return !stay
    }

    /** Whether a batch that [failed] whole stays queued for another run; after a few it is passed over. */
    private fun UnreadRuns.keeps(
        loginId: String,
        batch: List<String>,
        failed: Boolean,
    ): Boolean {
        if (!failed) read(loginId)
        return failed && !givesUp(loginId, batch)
    }

    /** Which of [ids] this finder has read already. */
    private suspend fun MailCache.readIds(
        loginId: String,
        ids: List<String>,
    ): Set<String> =
        objects(loginId, CacheKind.Dates, DateRecord.serializer(), ids)
            .filterValues { it.version == DATE_FINDER_VERSION }
            .keys

    private companion object {
        /** How many queued mails one turn takes; their envelopes come in one request. */
        const val CHUNK = 25

        /** How many bodies one request reads. */
        const val BODY_BATCH = 5
    }
}
