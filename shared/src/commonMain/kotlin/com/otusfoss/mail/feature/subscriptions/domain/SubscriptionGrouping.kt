package com.otusfoss.mail.feature.subscriptions.domain

import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.newsletters.domain.SubscriptionKey

/**
 * The newsletters among these mails, the one that sent last first: one per account, `List-Id` and
 * site of the way out, or per sender address for mail without an id. Mail that names neither is left
 * out.
 */
fun Iterable<NewsletterMail>.subscriptions(): List<Subscription> =
    filter { it.listId != null || it.address.isNotBlank() }
        .distinctBy { it.accountId to it.message.emailId }
        .sortedByDescending { it.received }
        .groupBy { SubscriptionKey.of(it.accountId, it.listId, it.address, it.site) }
        .map { (key, mails) -> subscription(key, mails) }

/**
 * These newsletters with only the mail [scope] shows, the one that sent last first. One list can write
 * to several of the user's addresses, each with its own way out, so a page for one address must
 * never offer another's.
 */
fun List<Subscription>.within(scope: MailScopeChoice): List<Subscription> =
    mapNotNull { row ->
        row.mails
            .filter { scope.counts(it) }
            .ifEmpty { null }
            ?.let { subscription(row.key, it) }
    }.sortedByDescending { it.newest.received }

/**
 * Whether a row counts [mail] in this scope. For one address that is only mail that reached it: the
 * delivery headers name it, or To or Cc do while those headers name none of their addresses, as
 * behind an alias. Mail the address sent does not count.
 */
fun MailScopeChoice.counts(mail: NewsletterMail): Boolean {
    if (this !is MailScopeChoice.Address) return shows(mail.message)
    val wanted = EmailAddressKey(address)
    val delivered = mail.deliveredTo.map { EmailAddressKey(it) }.toSet()
    val written = (mail.message.to + mail.message.cc).map { EmailAddressKey(it.address) }
    return mail.accountId == accountId &&
        (wanted in delivered || (wanted in written && written.none { it in delivered }))
}

/**
 * The newest mail naming a way out, among those from the domain that sent most of them, so a single
 * mail from elsewhere does not decide where Unsubscribe goes.
 */
private fun List<NewsletterMail>.wayOut(): NewsletterMail? =
    filter { it.unsubscribe != null }
        .groupBy {
            it.address
                .substringAfterLast('@')
                .trim()
                .lowercase()
        }.values
        .maxByOrNull { it.size }
        ?.first()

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
        name = name.ifBlank { key.label }.take(MAX_NAME),
        newest = newest,
        leavable = mails.wayOut(),
        addresses = addresses.take(MAX_ADDRESSES),
        mails = mails,
    )
}

/** A sender writes names and can send from any number of addresses, so neither grows without end. */
private const val MAX_NAME = 120
private const val MAX_ADDRESSES = 20
