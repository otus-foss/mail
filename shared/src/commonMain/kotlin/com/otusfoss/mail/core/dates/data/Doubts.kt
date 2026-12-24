package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.JmapException
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * The mails a server stopped answering at. They are asked for after the others and one at a time,
 * the one that waited longest first, so one that takes the server down holds up no other. It lasts
 * for this process only.
 */
internal class Doubts(
    private val time: TimeSource = TimeSource.Monotonic,
) {
    private val turns = Turns<MessageKey>()

    fun add(
        loginId: String,
        ids: Collection<String>,
    ) = turns.take(ids.map { MessageKey(loginId, it) })

    /** 0 for a mail not in doubt, and higher the later it failed. */
    fun rank(
        loginId: String,
        id: String,
    ): Int = turns.rank(MessageKey(loginId, id))

    /**
     * [ids] in requests of at most [size], those in doubt last. Each of those is on its own, unless
     * the server is known to be well and they can be asked [together].
     */
    fun requests(
        loginId: String,
        ids: List<String>,
        size: Int,
        together: Boolean = false,
    ): List<List<String>> {
        val (doubted, others) = ids.partition { rank(loginId, it) > 0 }
        return others.chunked(size) + doubted.sortedBy { rank(loginId, it) }.chunked(if (together) size else 1)
    }

    /**
     * One [request] about [ids]. When it is cut off after [STALLED] or longer, they are in doubt
     * from then on: the server may never answer it, and else it would be asked first after each cut.
     */
    suspend fun <T> timing(
        loginId: String,
        ids: Collection<String>,
        request: suspend () -> T,
    ): T {
        val asked = time.markNow()
        return try {
            request()
        } catch (cut: CancellationException) {
            if (asked.elapsedNow() >= STALLED) add(loginId, ids)
            throw cut
        }
    }

    /**
     * [ask] about [ids], which are in doubt from then on when the server stops answering. One in
     * doubt is asked about only once the server answers [probe], so that a server still starting
     * again does not put it behind the mail that stopped it.
     */
    suspend fun <T> noting(
        loginId: String,
        ids: Collection<String>,
        probe: suspend () -> Unit,
        ask: suspend () -> T,
    ): T {
        if (ids.any { rank(loginId, it) > 0 }) probe()
        return try {
            ask()
        } catch (error: JmapException) {
            if (mayBeOneMails(error)) add(loginId, ids)
            throw error
        }
    }

    private companion object {
        val STALLED = 10.seconds
    }
}
