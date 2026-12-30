package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.messages.data.UnreadRuns
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlin.time.TimeSource

/**
 * What reading ahead could not read, which decides what it asks for next and what counts against a
 * mail. A failure counts only when the server gave the login a body in the same pass, which shows
 * that the mail is at fault and not the server. A mail that fails before that is in doubt. See
 * [Doubts].
 */
internal class AheadFailures(
    time: TimeSource,
) {
    private val counts = UnreadRuns()
    private val doubts = Doubts(time)

    /** The mails that failed in this pass and stay queued, which it does not ask for again. */
    private val skipped = mutableSetOf<MessageKey>()

    /** The logins whose server gave a body in this pass. */
    private val served = mutableSetOf<String>()

    /** A new pass asks again for what failed before. */
    fun newPass() {
        skipped.clear()
        served.clear()
    }

    /**
     * Those of [ids] this pass may still ask envelopes for, as [Doubts.requests] orders them. Once
     * the server gave a body, those in doubt are asked together again.
     */
    fun requests(
        loginId: String,
        ids: List<String>,
        size: Int,
    ): List<List<String>> {
        val open = ids.filterNot { MessageKey(loginId, it) in skipped }
        return doubts.requests(loginId, open, size, together = loginId in served)
    }

    /** [ids] in requests for their bodies, where a mail in doubt is always on its own. */
    fun bodyRequests(
        loginId: String,
        ids: List<String>,
        size: Int,
    ): List<List<String>> = doubts.requests(loginId, ids, size)

    fun rank(
        loginId: String,
        id: String,
    ): Int = doubts.rank(loginId, id)

    /** One [request] about [ids], as [Doubts.timing] watches it. */
    suspend fun <T> timing(
        loginId: String,
        ids: Collection<String>,
        request: suspend () -> T,
    ): T = doubts.timing(loginId, ids, request)

    /** [ask] about [ids] as [Doubts.noting] does, with no [probe] once the server gave a body. */
    suspend fun <T> asking(
        loginId: String,
        ids: Collection<String>,
        probe: suspend () -> Unit,
        ask: suspend () -> T,
    ): T = doubts.noting(loginId, ids, { if (loginId !in served) probe() }, ask)

    /**
     * The server gave [loginId] a body, so what failed earlier in this pass was those mails' fault.
     * Returns the ones that have now failed often enough to be passed over.
     */
    fun gaveBody(loginId: String): Set<String> {
        if (!served.add(loginId)) return emptySet()
        return skipped
            .filter { it.loginId == loginId && counts.givesUp(loginId, it.emailId) }
            .map { it.emailId }
            .toSet()
    }

    /** Which of the [failed] mails stay queued. This pass does not ask for them again. */
    fun stillQueued(
        loginId: String,
        failed: Set<String>,
    ): Set<String> {
        if (loginId !in served) doubts.add(loginId, failed)
        val later = failed.filterNot { loginId in served && counts.givesUp(loginId, it) }.toSet()
        skipped += later.map { MessageKey(loginId, it) }
        return later
    }

    /** Whether a turn goes on after a request that read nothing: its mails are to blame, or none. */
    fun mayGoOn(
        loginId: String,
        later: Set<String>,
    ): Boolean = later.isEmpty() || loginId in served
}
