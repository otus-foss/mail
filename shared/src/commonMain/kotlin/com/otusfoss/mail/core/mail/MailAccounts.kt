package com.otusfoss.mail.core.mail

import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapLoginAccount
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.core.jmap.login.JmapLogin

/** One login's connection and the JMAP account that holds its mail. */
internal typealias MailAccount = JmapLoginAccount

/** [login]'s mail account. Throws [com.otusfoss.core.jmap.JmapException.Unsupported] when it has none. */
internal suspend fun JmapConnections.mailAccount(login: JmapLogin): MailAccount = account(login, JmapCapability.MAIL)

/** The mail account of the saved login [loginId], or null once the login was removed. */
internal suspend fun JmapConnections.mailAccount(loginId: String): MailAccount? = account(loginId, JmapCapability.MAIL)

/**
 * [use]'s result on the mail account of [loginId]; null once the login was removed, or when the
 * server or the saved logins fail. For optional work whose failure the user need not see.
 */
internal suspend fun <T> JmapConnections.withMailAccount(
    loginId: String,
    use: suspend (MailAccount) -> T?,
): T? = jmapCallOr(null) { mailAccount(loginId)?.let { use(it) } }

/**
 * Whether the server and this mail account both offer [capability]. Identities and submission must
 * live in the account that holds the drafts.
 */
internal fun MailAccount.mayUse(capability: String): Boolean =
    capability in session.capabilities && session.accounts[id]?.capabilities?.contains(capability) == true
