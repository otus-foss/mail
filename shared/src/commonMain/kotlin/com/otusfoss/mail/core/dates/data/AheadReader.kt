package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.objects
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.MailRead
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlin.time.TimeSource

/**
 * Reads the queued mails a few at a time: from the device where it has them, else from the server.
 * A mail that cannot be read stays queued for a later pass, and is passed over once it failed in a
 * few passes that read others.
 */
internal class AheadReader(
    private val connections: JmapConnections,
    private val mailboxes: Mailboxes,
    private val reach: () -> AheadReach,
    private val keep: suspend (account: MailCache, loginId: String, emails: List<EmailObject>) -> Unit,
    time: TimeSource,
    /** The version of the judge that is there now; null for none. */
    private val judge: () -> Int?,
    /** What is worth reading of a login's mail; null while its server's domain is unknown. */
    private val rulesFor: suspend (JmapLogin) -> AheadRules?,
) {
    private val failures = AheadFailures(time)

    /**
     * The queued mails whose envelope asked for their body. It is not asked again when a pass is
     * cut before the body comes, so that passes too short for both still get on.
     */
    private val judged = mutableSetOf<MessageKey>()

    /** Mails of one of a login's queues: [older] for what the first pass found. */
    private data class Turn(
        val ids: List<String>,
        val older: Boolean,
    )

    fun newPass() = failures.newPass()

    /** Reads the next few mails of [login]'s queues; false once there is nothing more to do now. */
    suspend fun step(
        login: JmapLogin,
        place: AheadPlace,
    ): Boolean {
        val turn = next(place) ?: return false
        val missing = readFromDevice(place, turn)
        return missing != null && (missing.isEmpty() || fetch(login, place, turn.copy(ids = missing)))
    }

    /** New mail before what the first pass found, and the mails in doubt of either after both. */
    private suspend fun next(place: AheadPlace): Turn? =
        place.saved()?.let { saved ->
            listOf(Turn(saved.arrived, older = false), Turn(saved.older.orEmpty(), older = true))
                .filter { mayRead(it.older) }
                .flatMap { queue -> failures.requests(place.loginId, queue.ids, CHUNK).map { queue.copy(ids = it) } }
                .minByOrNull { failures.rank(place.loginId, it.ids.first()) }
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
        val (known, unknown) = turn.ids.partition { MessageKey(login.id, it) in judged }
        // In queue order: a mail that arrived since is asked about before the older ones judged.
        val wanted =
            if (known.firstOrNull() == turn.ids.first()) {
                known
            } else {
                worthABody(login, mail, place, unknown.take(mail.session.getBatch))
            }
        return wanted != null &&
            failures
                .bodyRequests(login.id, wanted, BODY_BATCH)
                .all { mayRead(turn.older) && read(mail, place, it, turn.older) }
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
    ): List<String>? {
        val rules = rulesFor(login) ?: return null
        val envelopes = mail.reading(login.id, ids, { mail.envelopes(mailboxes, it, rules) })
        val worked = envelopes.found.isNotEmpty()
        val later = failures.stillQueued(login.id, envelopes.unreadable)
        val wanted =
            envelopes.found
                .filterValues { it.wanted }
                .keys
                .toList()
        judged += wanted.map { MessageKey(login.id, it) }
        place.finish(ids - wanted.toSet() - later, envelopes.found.values.mapNotNull { it.received })
        return wanted.takeIf { worked || failures.mayGoOn(login.id, later) }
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
        val bodies =
            mail.reading(loginId, ids, mail::bodies) { found ->
                if (mayRead(older)) keep(account, loginId, found.values.toList())
            }
        if (!mayRead(older)) return false
        val kept = account.readIds(loginId, ids)
        // None of those that came could be kept, which points at the server or the device.
        val unkept = if (kept.isEmpty()) bodies.found.keys else emptySet()
        val passedOver = if (kept.isEmpty()) emptySet() else failures.gaveBody(loginId)
        val later = failures.stillQueued(loginId, bodies.unreadable + unkept)
        place.finish(ids - later + passedOver)
        // Bodies that came and could not be kept end the turn too.
        return kept.isNotEmpty() || (unkept.isEmpty() && failures.mayGoOn(loginId, later))
    }

    /**
     * [request] about [ids], split as [readWhileAnswering] does. What a request answers goes to
     * [arrived] at once, so a pass that is cut keeps what it paid for.
     */
    private suspend fun <T> MailAccount.reading(
        loginId: String,
        ids: List<String>,
        request: suspend (List<String>) -> Map<String, T>,
        arrived: suspend (Map<String, T>) -> Unit = {},
    ): MailRead<T> =
        failures.asking(loginId, ids, ::answering) {
            readWhileAnswering(ids) { asked ->
                val found = failures.timing(loginId, asked) { request(asked) }
                arrived(found)
                found
            }
        }

    /** Which of [ids] this finder and its judge have read already. */
    private suspend fun MailCache.readIds(
        loginId: String,
        ids: List<String>,
    ): Set<String> =
        objects(loginId, CacheKind.Dates, DateRecord.serializer(), ids)
            .filterValues { it.isReadBy(judge()) }
            .keys

    private companion object {
        /** How many queued mails one turn takes; their envelopes come in one request. */
        const val CHUNK = 25

        /** How many bodies one request reads. */
        const val BODY_BATCH = 5
    }
}
