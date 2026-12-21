package com.otusfoss.mail.feature.compose.domain

import com.otusfoss.mail.core.messages.domain.SendIdentity

/** Saves the name mail from an identity shows in its From header (RFC 8621, `Identity/set`). */
fun interface SenderNameRepository {
    /** Replaces [identity]'s name with [name]. A failure leaves it unchanged. */
    suspend fun save(
        identity: SendIdentity,
        name: String,
    ): Result<Unit>
}
