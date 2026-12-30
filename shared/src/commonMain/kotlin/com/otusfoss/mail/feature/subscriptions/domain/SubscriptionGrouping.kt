package com.otusfoss.mail.feature.subscriptions.domain

import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.newsletters.domain.SubscriptionKey

/**
 * The newsletters among these mails, the one that sent last first: one per account and `List-Id`,
 * or per sender address for mail without one. Mail that names neither is left out.
 */
fun Iterable<NewsletterMail>.subscriptions(): List<Subscription> =
    filter { it.listId != null || it.address.isNotBlank() }
        .distinctBy { it.accountId to it.message.emailId }
        .sortedByDescending { it.received }
        .groupBy { SubscriptionKey.of(it.accountId, it.listId, it.address) }
        .map { (key, mails) -> subscription(key, mails) }

/**
 * These newsletters with only the mail [scope] shows, the one that sent last first. One list can write
 * to several of the user's addresses, each with its own way out, so a page for one address must
 * never offer another's.
 */
fun List<Subscription>.within(scope: MailScopeChoice): List<Subscription> =
    mapNotNull { row ->
        row.mails
            .filter { scope.shows(it.message) }
            .ifEmpty { null }
            ?.let { subscription(row.key, it) }
    }.sortedByDescending { it.newest.received }

private val NewsletterMail.accountId: String get() = message.location.accountId

private val NewsletterMail.address: String get() = message.sender.address

/** The newsletter [key] of [mails], newest first. */
private fun subscription(
    key: SubscriptionKey,
    mails: List<NewsletterMail>,
): Subscription {
    val newest = mails.first()
    val addresses = mails.map { it.address.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
    // A list several people write to goes by its own name, anything else by its sender's.
    val name = newest.listName.takeIf { addresses.size > 1 } ?: newest.message.sender.name
    return Subscription(
        key = key,
        name = name.ifBlank { key.newsletter.substringAfter(':') }.take(MAX_NAME),
        newest = newest,
        leavable = mails.firstOrNull { it.unsubscribe != null },
        addresses = addresses.take(MAX_ADDRESSES),
        mails = mails,
    )
}

/** A sender writes names and can send from any number of addresses, so neither grows without end. */
private const val MAX_NAME = 120
private const val MAX_ADDRESSES = 20
