package com.otusfoss.mail.feature.inbox.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/** The text over a feed's rows: a failed action the user has not refreshed away, and what a load could not do. */
internal class FeedNotice(
    private val dates: () -> DateFormatter,
) {
    var shown by mutableStateOf<String?>(null)
        private set
    private var reported: String? = null

    private val reports = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val failures: Flow<String> = reports.asSharedFlow()

    fun report(text: String) {
        reports.tryEmit(text)
        reported = text
        shown = text
    }

    fun forgetReport() {
        reported = null
    }

    /** Shows what a load says, [text], after a reported failure; null shows that alone. */
    fun show(text: String?) {
        shown = loadNotice(reported, text)
    }

    /** Names the accounts [snapshot] lacks, if any. */
    fun show(snapshot: InboxSnapshot) {
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        show(snapshot.unavailable.takeIf { it.isNotEmpty() }?.notice(snapshot.accounts, now, dates()))
    }
}
