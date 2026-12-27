package com.otusfoss.mail.core.newsletters.data

import com.otusfoss.core.avatar.AvatarDomainResolver
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SHARED_MAIL_PROVIDERS
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import com.otusfoss.mail.core.messages.domain.isVerified
import com.otusfoss.mail.core.messages.domain.mailtoRequest

/** Which address of a list's `mailto:` link may get mail from the user. */
internal class ListAddresses(
    private val domains: AvatarDomainResolver,
) {
    /**
     * The first address before the [link]'s `?` on the registrable domain of the From domain the
     * user's server confirmed for [sender] ([isVerified]), and not on the registrable domain of any
     * of the user's [own] addresses, so none when the sender is unconfirmed or shares the user's
     * domain. A site of [SHARED_MAIL_PROVIDERS] is no sender's own, so there only the sender's own
     * address counts. Header text such as `List-Id` does not widen this, since the sender writes it.
     * `to`, `cc`, and `bcc` fields are ignored, so a link cannot add recipients.
     */
    suspend fun find(
        link: String,
        sender: MailSender,
        own: List<String>,
    ): String? {
        val confirmed = sender.takeIf { it.isVerified }?.brandDomain?.let { registrableDomain(it) }
        if (confirmed == null || own.any { registrableDomain(it.host) == confirmed }) return null
        return mailtoRequest(link.substringBefore('?'))
            ?.to
            ?.map { it.address.trim() }
            ?.firstOrNull {
                registrableDomain(it.host) == confirmed &&
                    (confirmed !in SHARED_MAIL_PROVIDERS || it.equals(sender.address, ignoreCase = true))
            }
    }

    /** [how] with the site it goes to ([Unsubscribe.site]). */
    suspend fun sited(how: Unsubscribe): Unsubscribe = how.sited(domains)

    private val String.host: String get() = substringAfterLast('@', "")

    private suspend fun registrableDomain(host: String): String? =
        host
            .trim()
            .trimEnd('.')
            .lowercase()
            .ifEmpty { null }
            ?.let { domains.resolve(it) }
            ?.lowercase()
}
