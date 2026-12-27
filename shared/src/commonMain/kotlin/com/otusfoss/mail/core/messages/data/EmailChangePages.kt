package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.ChangesMethod
import com.otusfoss.core.jmap.ChangesResult
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount

/**
 * Every page of `Email/changes` since [since] (RFC 8620, section 5.2), oldest first. Null when the
 * server forgot that state or the account is more than [upTo] changes behind. Pages are sized to end
 * at [limit] and asked for whole past it. A page counts as at least [SMALL_PAGE] changes, so a server
 * that sends little or nothing a page cannot keep this asking. [beforePage] runs before each page is
 * asked for, and can end the reading by throwing.
 */
internal suspend fun MailAccount.emailChangePages(
    since: String,
    limit: Int,
    beforePage: () -> Unit = {},
    upTo: Int = limit,
): List<ChangesResult>? =
    try {
        readPages(since, limit, upTo, beforePage)
    } catch (error: JmapException.MethodError) {
        if (error.type != CANNOT_CALCULATE_CHANGES) throw error
        null
    }

private suspend fun MailAccount.readPages(
    since: String,
    limit: Int,
    upTo: Int,
    beforePage: () -> Unit,
): List<ChangesResult>? {
    val pages = mutableListOf<ChangesResult>()
    var state = since
    var left = upTo
    val pastLimit = upTo - limit
    var largest = LARGE_PAGE
    while (left > 0) {
        beforePage()
        val page =
            try {
                val inLimit = if (left > pastLimit) left - pastLimit else left
                connection.call(ChangesMethod(EmailType, id, state, minOf(largest, inLimit)))
            } catch (error: JmapException.MethodError) {
                if (largest == SMALL_PAGE || error.type !in PAGE_REFUSALS) throw error
                largest = SMALL_PAGE
                continue
            }
        pages += page
        if (!page.hasMoreChanges) return pages
        state = page.newState
        left -= maxOf(page.created.size + page.updated.size + page.destroyed.size, SMALL_PAGE)
    }
    return null
}

private const val CANNOT_CALCULATE_CHANGES = "cannotCalculateChanges"

/** Pages carry only ids, so thousands of them cost less than another round trip on a slow link. */
private const val LARGE_PAGE = 5_000

/** What a server that refuses a large page is asked for instead. */
private const val SMALL_PAGE = 100

/** How a server may refuse a page for its size (RFC 8620, sections 3.6.2 and 5.1). */
private val PAGE_REFUSALS = setOf("invalidArguments", "requestTooLarge")
