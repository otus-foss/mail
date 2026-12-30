package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.mail.EmailAddress
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.domain.Delivery
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.displayAddress

/** How this email from [sender] reached the user, by its topmost delivery headers. */
internal fun EmailObject.delivery(sender: MailSender): Delivery =
    Delivery(
        mailbox = deliveredTo.topmost(),
        originalTo = originalTo.topmost(),
        alias = sender.brandDomain?.let { namedAlias(it) ?: spelledAlias(sender.address, it) }.orEmpty(),
    )

private fun List<List<EmailAddress>?>?.topmost(): String =
    this
        ?.firstOrNull()
        ?.firstOrNull()
        ?.email
        .orEmpty()
        .trim()
        .displayAddress()

/*
 * A forwarding service sends on what reaches an alias of the user's, puts a reverse alias in the
 * sender's place, and takes the answer to it from the user's mailbox only. Some name the alias in a
 * header, others spell it in the reverse alias. Any sender can do either, so both count only for the
 * domain [verified] by the user's server, and no sender can drop a stranger's address from Reply all.
 */

/** The alias a header names, when the sender is on the service's domain or on the alias's own. */
private fun EmailObject.namedAlias(verified: String): String? {
    val alias = simpleLoginEnvelopeTo.orEmpty().trim().displayAddress()
    val forwarded = simpleLoginType?.trim().equals("Forward", ignoreCase = true)
    val trusted = listOf(SIMPLELOGIN_DOMAIN, alias.domain()).any { it.equals(verified, ignoreCase = true) }
    return alias.takeIf { forwarded && trusted && it.isNotEmpty() }
}

/** The address in To or Cc that the reverse alias spells: [from], or the one in Reply-To. */
private fun EmailObject.spelledAlias(
    from: String,
    verified: String,
): String? {
    val reverseAliases = listOf(from) + replyTo.orEmpty().map { it.email.trim() }
    return (to.orEmpty() + cc.orEmpty())
        .map { it.email.trim().displayAddress() }
        .firstOrNull { alias ->
            alias.domain().equals(verified, ignoreCase = true) && reverseAliases.any { it.spells(alias) }
        }
}

/**
 * Whether this reverse alias spells [alias], on the same domain: ahead of the person it stands for,
 * as in `shop+ann=example.com@alias.example`, or after them, as in
 * `ann_at_example.com_shop@alias.example`.
 */
private fun String.spells(alias: String): Boolean {
    val local = substringBeforeLast('@').lowercase()
    val name = alias.substringBeforeLast('@').lowercase()
    val ahead = local.startsWith("$name+") && '.' in local.removePrefix("$name+").substringAfter('=', "")
    val after = local.endsWith("_$name") && '.' in local.removeSuffix("_$name").substringAfter("_at_", "")
    return (ahead || after) && domain().equals(alias.domain(), ignoreCase = true)
}

private fun String.domain(): String = substringAfterLast('@', "")

/** The one domain a header-naming service sends reverse aliases from besides the alias's own. */
private const val SIMPLELOGIN_DOMAIN = "simplelogin.co"
