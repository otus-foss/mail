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
import com.otusfoss.mail.core.remoteimages.domain.MessageKey

/**
 * Reads the queued mails a few at a time: from the device where it has them, else from the server.
 * A mail that cannot be read stays queued for a later pass, and after a few passes it is passed over.
 */
internal class AheadReader(
    private val connections: JmapConnections,
    private val mailboxes: Mailboxes,
    private val reach: () -> AheadReach,
    private val keep: suspend (account: MailCache, loginId: String, emails: List<EmailObject>) -> Unit,
    /** What is worth reading of a login's mail; null while its server's domain is unknown. */
    private val rulesFor: suspend (JmapLogin) -> AheadRules?,
) {
    private val failures = UnreadRuns()

    /** The mails that failed in this pass, which it does not ask for again. */
    private val skipped = mutableSetOf<MessageKey>()

    /** The next mails of a login's queues, new mail before what the first pass found. */
    private data class Turn(
        val ids: List<String>,
        val older: Boolean,
    )

    /** A new pass asks again for what failed before. */
    fun newPass() = skipped.clear()

    /** Reads the next few mails of [login]'s queues; false once there is nothing more to do now. */
    suspend fun step(
        login: JmapLogin,
        place: AheadPlace,
    ): Boolean {
        val turn = next(place) ?: return false
        val missing = readFromDevice(place, turn)
        return missing != null && (missing.isEmpty() || fetch(login, place, turn.copy(ids = missing)))
    }

    private suspend fun next(place: AheadPlace): Turn? =
        place.saved()?.let { saved ->
            fun List<String>.waiting() = filterNot { MessageKey(place.loginId, it) in skipped }
            val arrived = saved.arrived.waiting()
            val older = arrived.isEmpty()
            val ids = (if (older) saved.older.orEmpty().waiting() else arrived).take(CHUNK)
            Turn(ids, older).takeIf { ids.isNotEmpty() && mayRead(older) }
        }

    private fun mayRead(older: Boolean): Boolean =
        reach().let { it == AheadReach.Everything || (!older && it == AheadReach.NewMail) }

    /**
     * Takes off the queue what has a record or a body on the device. Returns the rest, or null once
     * nothing may be read any more.
     */
    private suspend fun readFromDevice(
        place: AheadPlace,
        turn: Turn,
    ): List<String>? {
        val account = place.account
        val loginId = place.loginId
        val unread = turn.ids - account.readIds(loginId, turn.ids)
        val onDevice = account.objects(loginId, CacheKind.Body, EmailObject.serializer(), unread)
        if (onDevice.isNotEmpty()) keep(account, loginId, onDevice.values.toList())
        if (!mayRead(turn.older)) return null
        val missing = unread.filterNot { it in onDevice }
        place.finish(turn.ids - missing.toSet())
        return missing
    }

    /** Reads mails from the server, of which the device has neither a record nor a body. */
    private suspend fun fetch(
        login: JmapLogin,
        place: AheadPlace,
        turn: Turn,
    ): Boolean {
        val mail = connections.mailAccount(login)
        val wanted = worthABody(login, mail, place, turn.ids.take(mail.session.getBatch))
        return wanted != null &&
            wanted.chunked(BODY_BATCH).all { mayRead(turn.older) && read(mail, place, it, turn.older) }
    }

    /**
     * Asks the envelopes of [ids], and takes off the queue what holds no dates or is gone. Returns
     * those whose bodies to read, or null when the login's turn ends here.
     */
    private suspend fun worthABody(
        login: JmapLogin,
        mail: MailAccount,
        place: AheadPlace,
        ids: List<String>,
    ): Set<String>? {
        val rules = rulesFor(login) ?: return null
        val envelopes = mail.envelopes(mailboxes, ids, rules)
        val later = stillQueued(login.id, envelopes.unreadable, worked = envelopes.found.isNotEmpty())
        val wanted = envelopes.found.filterValues { it.wanted }.keys
        place.finish(ids - wanted - later, envelopes.found.values.mapNotNull { it.received })
        // Several that all failed point at the server rather than at one mail.
        return wanted.takeUnless { envelopes.found.isEmpty() && later.size > 1 }
    }

    /** Reads the bodies of [ids] and keeps their records; false when the login's turn ends here. */
    private suspend fun read(
        mail: MailAccount,
        place: AheadPlace,
        ids: List<String>,
        older: Boolean,
    ): Boolean {
        val account = place.account
        val loginId = place.loginId
        val bodies = mail.bodies(ids)
        if (!mayRead(older)) return false
        keep(account, loginId, bodies.found.values.toList())
        val kept = account.readIds(loginId, ids)
        // None of those that came could be kept, which points at the server or the device.
        val unkept = if (kept.isEmpty()) bodies.found.keys else emptySet()
        val later = stillQueued(loginId, bodies.unreadable + unkept, worked = kept.isNotEmpty())
        place.finish(ids - later)
        return kept.isNotEmpty() || (bodies.found.isEmpty() && later.size <= 1)
    }

    /**
     * Which of the [failed] mails stay queued. This pass does not ask for them again, and once they
     * failed in a few passes they are passed over. When several failed and none [worked], the
     * server is at fault rather than one of them, so that counts against none.
     */
    private fun stillQueued(
        loginId: String,
        failed: Set<String>,
        worked: Boolean,
    ): Set<String> {
        val later =
            if (!worked && failed.size > 1) failed else failed.filterNot { failures.givesUp(loginId, it) }.toSet()
        skipped += later.map { MessageKey(loginId, it) }
        return later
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
