package com.otusfoss.mail.core.newsletters.domain

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import kotlinx.serialization.Serializable

/**
 * One account's newsletter: the id in its `List-Id` header with the site its way out goes to, since
 * anyone can write another list's id, or its sender's address when it has no id. None counts case.
 */
@Serializable
data class SubscriptionKey(
    val accountId: String,
    val newsletter: String,
) {
    /** The key without a site, which is how lists left before sites counted are stored. */
    val withoutSite: SubscriptionKey get() = copy(newsletter = newsletter.substringBefore(SITE))

    /** The list's id or the sender's address, to show where a row has no name. */
    val label: String get() = withoutSite.newsletter.substringAfter(':')

    companion object {
        /** The newsletter that sent [message], which [how] leaves. */
        fun of(
            message: MailMessage,
            how: Unsubscribe,
        ): SubscriptionKey = of(message.location.accountId, how.listId, message.sender.address, how.site)

        fun of(
            accountId: String,
            listId: String?,
            senderAddress: String,
            site: String? = null,
        ): SubscriptionKey {
            val list = listId?.ifBlank { null }
            val newsletter = (list?.let { "list:$it" } ?: "from:${senderAddress.trim()}").take(MAX_LENGTH)
            val goesTo = site?.takeIf { list != null }?.let { "$SITE${it.take(MAX_LENGTH)}" }.orEmpty()
            return SubscriptionKey(accountId, (newsletter + goesTo).lowercase())
        }

        /** A sender writes both headers, so a key is cut before it is kept on the device. */
        private const val MAX_LENGTH = 300

        /** No header value holds a line break, so no list id can end in another list's site. */
        private const val SITE = '\n'
    }
}
