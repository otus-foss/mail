package com.otusfoss.mail.core.messages.presentation

import com.otusfoss.core.avatar.AvatarRequest
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.isUsableAddress

/**
 * Null for an address that is not usable, and for a sender whose mail failed DMARC, so neither loads
 * another person's photo or website icon.
 */
internal fun MailSender.avatarRequest(): AvatarRequest? =
    AvatarRequest(accountKey, address, name, brandDomain).takeIf { address.isUsableAddress() && !failedCheck }
