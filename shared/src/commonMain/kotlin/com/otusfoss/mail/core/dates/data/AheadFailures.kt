package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.JmapException
import com.otusfoss.mail.core.messages.data.UnreadRuns
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlin.time.TimeSource

/**
 * What reading ahead could not read, which decides what it asks for next and what counts against a
 * mail. A login is in trouble from a request that failed as a whole, without an answer or with
 * none of several mails read, until its server gives a body again. The server rather than one mail
 * is at fault until then, so no failure counts, and each mail that fails is in doubt. See [Doubts].
 */
internal class AheadFailures(
    time: TimeSource,
) {
    private val counts = UnreadRuns()
    private val doubts = Doubts(time)
    private val troubled = mutableSetOf<String>()

    /** The mails that failed in this pass, which it does not ask for again. */
    private val skipped = mutableSetOf<MessageKey>()

    /** A new pass asks again for what failed before. */
    fun newPass() = skipped.clear()

    /** Those of [ids] this pass may still ask for, as [Doubts.requests] orders them. */
    fun requests(
        loginId: String,
        ids: List<String>,
        size: Int,
    ): List<List<String>> = doubts.requests(loginId, ids.filterNot { MessageKey(loginId, it) in skipped }, size)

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

    /** [ask] about [ids] as [Doubts.noting] does; a failed request puts the login in trouble. */
    suspend fun <T> asking(
        loginId: String,
        ids: Collection<String>,
        probe: suspend () -> Unit,
        ask: suspend () -> T,
    ): T =
        try {
            doubts.noting(loginId, ids, probe, ask)
        } catch (error: JmapException) {
            troubled += loginId
            throw error
        }

    /** The server gave [loginId] a body, so it is in no trouble any more. */
    fun gaveBody(loginId: String) {
        troubled -= loginId
    }

    /**
     * Which of the [failed] mails stay queued; [worked] when others of their request were read.
     * This pass does not ask for them again. While the login is not in trouble, a mail that failed
     * in a few passes is passed over.
     */
    fun stillQueued(
        loginId: String,
        failed: Set<String>,
        worked: Boolean,
    ): Set<String> {
        if (!worked && failed.size > 1) troubled += loginId
        if (loginId in troubled) doubts.add(loginId, failed)
        val later =
            if (loginId in troubled) failed else failed.filterNot { counts.givesUp(loginId, it) }.toSet()
        skipped += later.map { MessageKey(loginId, it) }
        return later
    }

    /** Whether a turn goes on after a request that read nothing: one mail is to blame, or none. */
    fun mayGoOn(
        loginId: String,
        later: Set<String>,
    ): Boolean = later.isEmpty() || loginId !in troubled
}
