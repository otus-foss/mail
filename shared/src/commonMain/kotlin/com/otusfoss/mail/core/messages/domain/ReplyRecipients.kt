package com.otusfoss.mail.core.messages.domain

import com.otusfoss.mail.core.mail.EmailAddressKey

/** Whom a reply goes to, without the user's own addresses. */
internal data class ReplyRecipients(
    val to: List<MailSender>,
    val cc: List<MailSender>,
)

/**
 * A reply goes to the Reply-To addresses, else the sender, or [fromSelf] to the recipients of a
 * message the user sent. With [all] it keeps everyone else on the message, without the addresses it
 * reached the user by. The draft and the reply button both ask here, so the button names whom the
 * draft goes to.
 */
internal fun OriginalMessage.replyRecipients(
    all: Boolean,
    fromSelf: Boolean,
    isOwn: (MailSender) -> Boolean,
): ReplyRecipients {
    val primary = if (fromSelf) to else replyTo.ifEmpty { listOf(from) }.map { it.unlessPosingAs(from) }
    val others = { people: List<MailSender> -> people.filterNot { delivery.isOwn(it.address) } }
    val addressed = if (all && !fromSelf) primary + others(to) else primary
    val addressedKeys = addressed.map { EmailAddressKey(it.address) }.toSet()
    val (direct, copied) =
        (addressed + if (all) others(cc) else emptyList())
            .distinctBy { EmailAddressKey(it.address) }
            // Mail without a From header still has a sender, with no address.
            .filterNot { it.address.isBlank() || isOwn(it) }
            .partition { EmailAddressKey(it.address) in addressedKeys }
    return ReplyRecipients(direct, copied)
}
