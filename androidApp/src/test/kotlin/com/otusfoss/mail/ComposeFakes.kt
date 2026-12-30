package com.otusfoss.mail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.ScheduledSends
import com.otusfoss.mail.core.messages.domain.SendCancel
import com.otusfoss.mail.core.messages.domain.SentMessage
import com.otusfoss.mail.feature.compose.presentation.ComposeExits
import com.otusfoss.mail.feature.compose.presentation.OutgoingDraft
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime

/** Exits for a compose page whose closing, discarding, and sending no test follows. */
internal object NoExits : ComposeExits {
    override fun close() = Unit

    override fun discarded(delete: () -> Unit) = Unit

    override fun send(
        draft: OutgoingDraft,
        at: LocalDateTime?,
    ) = Unit
}

/** Exits that remember how the page was left; a draft it hands over counts as [sent] at once, in [scope]. */
internal class RecordingExits(
    private val scope: CoroutineScope,
) : ComposeExits {
    var closed by mutableStateOf(false)
        private set
    var discarded = false
        private set
    var scheduledAt: LocalDateTime? = null
        private set
    val sent = mutableListOf<Draft>()

    override fun close() {
        closed = true
    }

    override fun discarded(delete: () -> Unit) {
        discarded = true
        close()
    }

    override fun send(
        draft: OutgoingDraft,
        at: LocalDateTime?,
    ) {
        scheduledAt = at
        scope.launch {
            sent += draft.ready()
            draft.sent()
        }
        close()
    }
}

/** A server that holds no scheduled mail and lets a send wait up to [maxDelaySeconds]. */
internal class NoScheduling(
    private val maxDelaySeconds: Long,
) : ScheduledSends {
    override suspend fun maxDelaySeconds(accountId: String) = maxDelaySeconds

    override suspend fun cancel(message: SentMessage) = SendCancel.Stopped

    override suspend fun sendNow(message: SentMessage) = Result.success(Unit)

    override suspend fun fileSent(accountId: String) = Unit

    override suspend fun held(
        accountId: String,
        emailId: String,
    ) = null
}
