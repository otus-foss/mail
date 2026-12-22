package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.ChangesMethod
import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapException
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
 * The mail created since [since] (RFC 8620, section 5.2), every page of it. Null when the server
 * forgot that state or the account is more than [MAX_PAGES] pages behind. [beforePage] runs before
 * each page is asked for, and can end the reading by throwing.
 */
internal suspend fun MailAccount.createdSince(
    since: String,
    beforePage: () -> Unit = {},
): CreatedMail? =
    try {
        createdPages(since, beforePage)
    } catch (error: JmapException.MethodError) {
        if (error.type != CANNOT_CALCULATE_CHANGES) throw error
        null
    }

private suspend fun MailAccount.createdPages(
    since: String,
    beforePage: () -> Unit,
): CreatedMail? {
    var created = CreatedMail(since)
    repeat(MAX_PAGES) {
        beforePage()
        val page = connection.call(ChangesMethod(EmailType, id, created.state, MAX_CHANGES))
        created = CreatedMail(page.newState, created.ids + page.created)
        if (!page.hasMoreChanges) return created
    }
    return null
}

private const val CANNOT_CALCULATE_CHANGES = "cannotCalculateChanges"
private const val MAX_CHANGES = 100

/** Pages carry only ids; an account further behind is read another way. */
private const val MAX_PAGES = 50
