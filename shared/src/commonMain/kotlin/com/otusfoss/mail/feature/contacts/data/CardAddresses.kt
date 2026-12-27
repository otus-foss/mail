package com.otusfoss.mail.feature.contacts.data

import com.otusfoss.core.avatar.avatarEmailKey
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapConnection
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapLoginAccount
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.QueryResult
import com.otusfoss.core.jmap.contacts.ContactCardType
import com.otusfoss.core.jscontact.Card
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mail.unlessRefused
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * The addresses on every card of the contacts account [accountId]. They start from the cards the last
 * contact sync kept in [cache]. A check then asks the server for the changes since (RFC 8620, section
 * 5.2) and how many cards it has. Only when that number matches does an address found on no card
 * count as [lack]ing: the kept cards can miss some, such as those past the sync's limit.
 */
internal class CardAddresses(
    private val connection: JmapConnection,
    private val accountId: String,
    private val cache: MailCache,
    private val nowMillis: () -> Long,
    private val decoding: CoroutineContext,
) {
    private val lock = Mutex()
    private var known: KnownCards? = null
    private var last: Check? = null

    fun isOf(contacts: JmapLoginAccount): Boolean = connection === contacts.connection && accountId == contacts.id

    /**
     * Whether the server has no card with [email], an [avatarEmailKey]. The lookups of a list share one
     * check, unless it was made before the latest of the [changes] counted on this device.
     */
    suspend fun lack(
        email: String,
        contacts: JmapLoginAccount,
        changes: Int,
    ): Boolean =
        lock.withLock {
            // The server is asked about an address on a card anyway, so that needs no check.
            if (known?.addresses?.contains(email) == true) return false
            val check = last?.takeIf { it.counts(changes) } ?: check(contacts, changes).also { last = it }
            check.complete && email !in known?.addresses.orEmpty()
        }

    private fun Check.counts(changes: Int): Boolean =
        this.changes == changes && nowMillis() - at in 0 until lifetime.inWholeMilliseconds

    private suspend fun check(
        contacts: JmapLoginAccount,
        changes: Int,
    ): Check {
        val started = nowMillis()
        val before = known ?: keptCards(contacts.login.id) ?: return Check(started, changes, complete = false)
        val answer =
            try {
                withTimeoutOrNull(CHECK_TIMEOUT) { Answer(connection.follow(before, contacts.session.getBatch)) }
            } catch (_: JmapException) {
                null
            }
        known = if (answer == null) before else answer.cards
        val lifetime = if (answer != null && answer.cards == null) UNKNOWN_LIFETIME else CHECK_LIFETIME
        return Check(started, changes, complete = answer?.cards != null, lifetime)
    }

    /** The cards of the last contact sync; null before the first one, or when they must be read again. */
    private suspend fun keptCards(loginId: String): KnownCards? {
        val kept = cache.contacts(loginId).firstOrNull { it.account.id == accountId }
        val state = kept?.account?.cardState ?: return null
        return withContext(decoding) { KnownCards(state, kept.cards.map { Card(id = it.id, emails = it.emails) }) }
    }

    /** [before] with the changes since; null when the server cannot give them all or has another number of cards. */
    private suspend fun JmapConnection.follow(
        before: KnownCards,
        max: Int,
    ): KnownCards? {
        lateinit var changes: ChangeCalls<Card>
        lateinit var count: JmapCall<QueryResult>
        val response =
            send {
                changes = changeCalls(ContactCardType, accountId, before.state, max, listOf("id", "emails"))
                count = call(QueryMethod(ContactCardType, accountId, limit = 1, extra = COUNTED))
            }
        val changed = changes.read(response)
        val fetched = changed?.fetched ?: return null
        val total = unlessRefused { response[count].total }
        val now =
            if (changed.changes.newState == before.state) {
                before
            } else {
                val (state, cards) = changed.applyTo(before.cards, fetched) { it.id }
                withContext(decoding) { KnownCards(state, cards) }
            }
        return now.takeIf { it.cards.size.toLong() == total }
    }

    /** One check, which began [at] that time after [changes] changes. [complete] says that no card is missing. */
    private class Check(
        val at: Long,
        val changes: Int,
        val complete: Boolean,
        val lifetime: Duration = CHECK_LIFETIME,
    )

    /** What the server said; its [cards] are null when they cannot be known. */
    private class Answer(
        val cards: KnownCards?,
    )

    private companion object {
        /** Long enough for the lookups of one list, since a contact added meanwhile shows only on the next one. */
        val CHECK_LIFETIME = 10.seconds

        /** When the server cannot tell, it is asked again as rarely as about an avatar it did not have. */
        val UNKNOWN_LIFETIME = 5.minutes

        /** Past this, searching for each sender is no slower. */
        val CHECK_TIMEOUT = 5.seconds
        val COUNTED = mapOf("calculateTotal" to JsonPrimitive(true))
    }
}

/** The [cards] of an account, with only their ids and addresses, at the `ContactCard` state [state]. */
private class KnownCards(
    val state: String,
    val cards: List<Card>,
) {
    val addresses: Set<String> =
        cards.flatMap { it.emails.orEmpty().values }.map { avatarEmailKey(it.address) }.toSet()
}
