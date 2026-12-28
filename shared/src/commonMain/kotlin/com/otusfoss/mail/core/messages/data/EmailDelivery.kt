package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.mail.EmailAddress
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.domain.Delivery
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.displayAddress
import com.otusfoss.mail.core.messages.domain.isVerified

/** How this email from [sender] reached the user, by its topmost delivery headers. */
internal fun EmailObject.delivery(sender: MailSender): Delivery =
    Delivery(
        mailbox = deliveredTo.topmost(),
        originalTo = originalTo.topmost(),
        alias = forwardAlias(sender),
    )

private fun List<List<EmailAddress>?>?.topmost(): String =
    this
        ?.firstOrNull()
        ?.firstOrNull()
        ?.email
        .orEmpty()
        .trim()
        .displayAddress()

/**
 * The alias a SimpleLogin forward came in on. Anyone can write SimpleLogin's headers, so they count
 * only when the user's server verified [sender] as a reverse alias: on SimpleLogin's domain, or on
 * the alias's own. No other sender can so drop someone's address from Reply all.
 */
private fun EmailObject.forwardAlias(sender: MailSender): String {
    val alias = simpleLoginEnvelopeTo.orEmpty().trim().displayAddress()
    val reverseAliasDomains = listOf(SIMPLELOGIN_DOMAIN, alias.substringAfterLast('@').lowercase())
    val forwarded = simpleLoginType?.trim().equals("Forward", ignoreCase = true)
    return alias.takeIf { forwarded && sender.isVerified && sender.brandDomain in reverseAliasDomains }.orEmpty()
}

/** The domain SimpleLogin's hosted service puts reverse aliases on. */
private const val SIMPLELOGIN_DOMAIN = "simplelogin.co"
