package com.otusfoss.mail.core.newsletters.domain

import kotlinx.serialization.Serializable

/**
 * One account's newsletter: the id in its `List-Id` header, or its sender's address when it has
 * none. Neither counts case.
 */
@Serializable
data class SubscriptionKey(
    val accountId: String,
    val newsletter: String,
) {
    companion object {
        fun of(
            accountId: String,
            listId: String?,
            senderAddress: String,
        ): SubscriptionKey {
            val newsletter = listId?.ifBlank { null }?.let { "list:$it" } ?: "from:${senderAddress.trim()}"
            return SubscriptionKey(accountId, newsletter.take(MAX_LENGTH).lowercase())
        }

        /** A sender writes both headers, so a key is cut before it is kept on the device. */
        private const val MAX_LENGTH = 300
    }
}
