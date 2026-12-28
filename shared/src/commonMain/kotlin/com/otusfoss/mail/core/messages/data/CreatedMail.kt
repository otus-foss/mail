package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount

/** The saved-value key of the `Email` state the cached emails match, which each list load writes. */
internal const val EMAIL_STATE = "state:Email"

/** The mail created since a saved `Email` state, and the [state] to follow from here. */
internal class CreatedMail(
    val state: String,
    val ids: List<String> = emptyList(),
)

/** The account's `Email` state now, by a `/get` of no ids (RFC 8620, section 5.1). */
internal fun emailStateNow(accountId: String) = GetMethod(EmailType, accountId, JmapIds.Of(emptyList()), listOf("id"))

/**
 * The mail created since [since], oldest first. Null when the server forgot that state or the
 * account is more than [MAX_CHANGES] changes behind. [beforePage] runs before each page of changes
 * is asked for, and can end the reading by throwing.
 */
internal suspend fun MailAccount.createdSince(
    since: String,
    beforePage: () -> Unit = {},
): CreatedMail? =
    emailChangePages(since, MAX_CHANGES, beforePage = beforePage)
        ?.let { pages -> CreatedMail(pages.last().newState, pages.flatMap { it.created }) }

/** An account further behind is read another way. */
private const val MAX_CHANGES = 5_000
