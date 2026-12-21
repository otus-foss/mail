package com.otusfoss.mail

import com.otusfoss.mail.core.messages.domain.ScheduledSends
import com.otusfoss.mail.core.messages.domain.SendCancel
import com.otusfoss.mail.core.messages.domain.SentMessage
import com.otusfoss.mail.feature.compose.presentation.ComposeExits
import com.otusfoss.mail.feature.compose.presentation.OutgoingDraft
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
