package com.otusfoss.mail.core.dates.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Numbers the turns of what waits in one line, so that whatever waited longest goes next. */
internal class Turns<T> {
    private val last = MutableStateFlow(emptyMap<T, Int>())

    /** Gives [keys] the latest turn. */
    fun take(keys: Collection<T>) =
        last.update { had ->
            val turn = (had.values.maxOrNull() ?: 0) + 1
            had + keys.map { it to turn }
        }

    /** Where [key] stands: 0 before its first turn, and higher the later its last one was. */
    fun rank(key: T): Int = last.value[key] ?: 0
}
