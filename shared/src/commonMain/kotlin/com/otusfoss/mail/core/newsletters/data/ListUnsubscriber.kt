package com.otusfoss.mail.core.newsletters.data

import com.otusfoss.core.avatar.AvatarDomainResolver
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.DraftSender
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SendTime
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import com.otusfoss.mail.core.messages.domain.isVerified
import com.otusfoss.mail.core.messages.domain.mailtoRequest
import com.otusfoss.mail.core.messages.domain.sendingAs
import com.otusfoss.mail.core.newsletters.domain.UnsubscribeResult
import com.otusfoss.mail.core.newsletters.domain.Unsubscriber

/**
 * Leaves a list by the first route that works. Mail to its `mailto:` address goes first, because
 * it travels through the account's server and the list never sees the device. Mail goes only when
 * the user's server confirmed the sender (DMARC pass) and the address is on that sender's domain,
 * so a forged message cannot make the user write to someone else. When that address fails the
 * checks in [mail] and [listAddress], a list that takes the RFC 8058 one-click request gets it from
 * the device. Any other list leaves its web page to the user.
 */
internal class ListUnsubscriber(
    private val drafts: DraftRepository,
    private val sender: DraftSender,
    private val domains: AvatarDomainResolver,
    private val post: OneClickPost = OneClickPost(),
) : Unsubscriber {
    override suspend fun unsubscribe(
        message: MailMessage,
        how: Unsubscribe,
    ): UnsubscribeResult =
        when {
            how.mail?.let { mail(message, it, how) } == true -> UnsubscribeResult.Done
            how.web != null && how.oneClick -> post.send(how.web)
            how.web != null -> UnsubscribeResult.OpenLink(how.web)
            else -> UnsubscribeResult.Failed
        }

    /**
     * Sends one plain request, from the identity the message was sent to, to the list address the
     * `mailto:` link names. The sender writes the link, so its body, subject, and any further
     * addresses are dropped, and the mail goes out with the fixed [DEFAULT_SUBJECT].
     */
    private suspend fun mail(
        message: MailMessage,
        link: String,
        how: Unsubscribe,
    ): Boolean {
        val identities = drafts.identities(message.location.accountId).map { it.sender }
        val to = listAddress(link, message, identities)
        val from = to?.let { sendingAs(message, how.deliveredTo, identities) }
        if (to == null || from == null) return false
        val accountId = message.location.accountId
        val draft =
            Draft(
                accountId = accountId,
                from = from,
                to = listOf(MailSender(to, to, accountId)),
                subject = DEFAULT_SUBJECT,
            )
        return sender.send(draft, answered = null, SendTime.Now).isSuccess
    }

    /**
     * The first address before the link's `?` on the registrable domain of the From domain the
     * user's server confirmed ([isVerified]), and not on the registrable domain of any of the user's
     * own addresses, so none when the sender is unconfirmed or shares the user's domain.
     * Header text such as `List-Id` does not widen this, since the sender writes it. `to`, `cc`, and
     * `bcc` fields are ignored, so a link cannot add recipients.
     */
    private suspend fun listAddress(
        link: String,
        message: MailMessage,
        identities: List<MailSender>,
    ): String? {
        val confirmed =
            message.sender
                .takeIf { it.isVerified }
                ?.brandDomain
                ?.let { registrableDomain(it) }
        val own =
            (identities.map { it.address } + message.location.accountAddress)
                .mapNotNull { registrableDomain(it.substringAfterLast('@', "")) }
        return mailtoRequest(link.substringBefore('?'))
            ?.to
            ?.map { it.address.trim() }
            ?.firstOrNull { address ->
                val domain = registrableDomain(address.substringAfterLast('@', ""))
                domain != null && domain == confirmed && domain !in own
            }
    }

    private suspend fun registrableDomain(host: String): String? =
        host
            .trim()
            .trimEnd('.')
            .lowercase()
            .ifEmpty { null }
            ?.let { domains.resolve(it) }
            ?.lowercase()

    /**
     * The address the list reached: the one the mail was [deliveredTo], else one in its To or Cc,
     * when an identity sends as it. A wildcard identity, such as `*@example.org`, sends as the exact
     * address under it, so a catch-all alias stays the only address the list knows. Null when none
     * matches: falling back to the sign-in address or another alias would tell the list about it.
     */
    private fun sendingAs(
        message: MailMessage,
        deliveredTo: List<String>,
        identities: List<MailSender>,
    ): MailSender? =
        (deliveredTo + (message.to + message.cc).map { it.address })
            .map { it.trim() }
            .firstNotNullOfOrNull { address ->
                identities.sendingAs(address) { it.address }?.copy(address = address.lowercase())
            }
}

/** The subject of every unsubscribe mail; list servers act on the address alone. */
private const val DEFAULT_SUBJECT = "unsubscribe"
