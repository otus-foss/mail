package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.text.findAllWithOneMatcher
import com.otusfoss.mail.core.mail.EmailObject

/**
 * The `Authentication-Results` fields that can count: none when the server at [serverSite] took the
 * mail from a signed-in user, since it judges no such mail and each field in it is the sender's.
 */
internal fun EmailObject.judgedResults(serverSite: String): List<String>? =
    authenticationResults.takeUnless { submittedBySignIn(receivedFields, serverSite) }

/**
 * Whether the `Received` lines in [fields], topmost first, say that the user's server took the mail
 * from a signed-in user. Its lines are the first run of them that name a host of [serverSite] after
 * `by`; a filter's hops through `localhost` belong to that run. Stalwart names `localhost` alone
 * for a mail submitted over JMAP, which counts on the topmost line only.
 */
internal fun submittedBySignIn(
    fields: List<String>?,
    serverSite: String,
): Boolean {
    val lines = fields.orEmpty()
    val jmap = lines.firstOrNull()?.let { isByLocalhost(it) && SIGNED_IN.containsMatchIn(it) } == true
    return jmap ||
        lines
            .dropWhile { !isBy(it, serverSite) }
            .takeWhile { isBy(it, serverSite) || (isByLocalhost(it) && !SIGNED_IN.containsMatchIn(it)) }
            .any(SIGNED_IN::containsMatchIn)
}

private fun isBy(
    line: String,
    serverSite: String,
): Boolean = BY_HOST.findAllWithOneMatcher(line).any { isOwnServer(it.groupValues[1], serverSite) }

private fun isByLocalhost(line: String): Boolean = isBy(line, "localhost")

private val BY_HOST = Regex("""(?:^|\s)by\s+([\w.-]+)""", RegexOption.IGNORE_CASE)

/**
 * The protocol words of a submission with sign-in (RFC 3848 and RFC 6531), and Postfix's note of
 * it. `LMTPA` is not one: a server delivers to its own mailboxes that way, such as Cyrus.
 */
private val SIGNED_IN =
    Regex("""\swith\s+(?:ESMTP|UTF8SMTP)S?A(?![\w-])|\(Authenticated sender:""", RegexOption.IGNORE_CASE)
