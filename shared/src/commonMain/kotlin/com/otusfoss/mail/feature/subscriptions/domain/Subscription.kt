package com.otusfoss.mail.feature.subscriptions.domain

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import com.otusfoss.mail.core.newsletters.domain.SubscriptionKey
import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant

/** One mail of a newsletter, as the Subscriptions page needs it. */
data class NewsletterMail(
    val message: MailMessage,
    val received: Instant,
    /** The id in its `List-Id`; null when it has none. */
    val listId: String? = null,
    /** The list's name in its `List-Id`; null when it has none. */
    val listName: String? = null,
    /** How this mail says to leave the list; null when it names no way. */
    val unsubscribe: Unsubscribe? = null,
    /** The addresses its delivery headers say it reached; empty without those headers. */
    val deliveredTo: List<String> = emptyList(),
    /** The [Unsubscribe.site] of its header, also when Mail would not use the address. */
    val site: String? = null,
)

/** One newsletter of one account. */
data class Subscription(
    val key: SubscriptionKey,
    val name: String,
    /** Its newest mail, which dates it and gives its avatar. */
    val newest: NewsletterMail,
    /**
     * The mail Unsubscribe acts on: the newest naming a way out from the domain that sent most of
     * those; null when none names one.
     */
    val leavable: NewsletterMail?,
    /** The addresses it sends from, the newest first, which its mail list filters by. */
    val addresses: List<String>,
    /** All of its mail, the newest first. */
    val mails: List<NewsletterMail>,
)

/** What a load has found so far. */
data class SubscriptionLoad(
    val found: List<Subscription>,
    /** The accounts that could not be read; their newsletters are then the ones the device holds. */
    val failedAccounts: Set<String> = emptySet(),
)

/** The newsletters in the user's mail; see docs/subscriptions.md. */
interface SubscriptionSource {
    /** From the mail the device holds, without asking a server. */
    suspend fun cached(): List<Subscription>

    /**
     * Reads each account's newsletter mail from its server, newest first, a page at a time. It fails
     * with a `LoginStoreException` when the accounts cannot be read.
     */
    fun load(): Flow<SubscriptionLoad>

    /**
     * [mail] as its server has it now, with everything unsubscribing reads; a list row holds only
     * part of that. Null when it cannot be read, or is only in Spam or Trash by now.
     */
    suspend fun reread(mail: NewsletterMail): NewsletterMail?
}
