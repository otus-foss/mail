package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.JmapException

/** What [readTogetherOrAlone] got: the objects [found] by id, and the ids that could not be read. */
internal class MailRead<T>(
    val found: Map<String, T>,
    val unreadable: Set<String> = emptySet(),
)

/** An answer too large to take, or one that does not read, as one hostile or broken mail causes. */
internal fun isUnreadableAnswer(error: JmapException): Boolean =
    error is JmapException.ResponseTooLarge || error is JmapException.NotJmap

/**
 * [read] of [ids] in one request. When that fails in a way [unreadable] names, each id is asked
 * alone, so one mail never holds up the others. Any other failure, such as of the connection or the
 * sign-in, throws.
 */
internal suspend fun <T> readTogetherOrAlone(
    ids: List<String>,
    unreadable: (JmapException) -> Boolean = ::isUnreadableAnswer,
    read: suspend (List<String>) -> Map<String, T>,
): MailRead<T> {
    suspend fun tried(asked: List<String>): Map<String, T>? =
        try {
            read(asked)
        } catch (error: JmapException) {
            if (!unreadable(error)) throw error
            null
        }
    tried(ids)?.let { return MailRead(it) }
    val alone = if (ids.size == 1) emptyMap() else ids.associateWith { tried(listOf(it)) }
    return MailRead(
        found = alone.values.filterNotNull().fold(emptyMap()) { all, one -> all + one },
        unreadable = ids.filter { alone[it] == null }.toSet(),
    )
}

/**
 * Counts the runs in a row in which a login could read none of the same mail, so that mail which
 * never reads cannot hold up the rest for good. It counts for this process only.
 */
internal class UnreadRuns {
    private val runs = mutableMapOf<String, Pair<Any?, Int>>()

    /** Counts one more run of [loginId] that could not read [mail]; true once it is time to pass over it. */
    fun givesUp(
        loginId: String,
        mail: Any?,
    ): Boolean {
        val before = runs[loginId]?.takeIf { it.first == mail }?.second ?: 0
        runs[loginId] = mail to before + 1
        return before + 1 >= MOST_RUNS
    }

    /** [loginId] read its mail, so the count starts again. */
    fun read(loginId: String) {
        runs.remove(loginId)
    }

    private companion object {
        const val MOST_RUNS = 3
    }
}
