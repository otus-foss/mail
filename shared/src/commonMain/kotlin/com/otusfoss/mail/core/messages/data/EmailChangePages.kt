package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.ChangesMethod
import com.otusfoss.core.jmap.ChangesResult
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount

/**
 * Every page of `Email/changes` since [since] (RFC 8620, section 5.2), oldest first. Null when the
 * server forgot that state or the account is more than [limit] changes behind. A page counts as at
 * least [SMALL_PAGE] of them, so a server that sends little or nothing a page cannot keep this
 * asking. Null too once [inTime] says no before a page. [beforePage] runs before each page is asked
 * for, and can end the reading by throwing.
 */
internal suspend fun MailAccount.emailChangePages(
    since: String,
    limit: Int,
    inTime: () -> Boolean = { true },
    beforePage: () -> Unit = {},
): List<ChangesResult>? =
    try {
        readPages(since, limit, inTime, beforePage)
    } catch (error: JmapException.MethodError) {
        if (error.type != CANNOT_CALCULATE_CHANGES) throw error
        null
    }

private suspend fun MailAccount.readPages(
    since: String,
    limit: Int,
    inTime: () -> Boolean,
    beforePage: () -> Unit,
): List<ChangesResult>? {
    val pages = mutableListOf<ChangesResult>()
    var state = since
    var left = limit
    var largest = LARGE_PAGE
    while (left > 0 && inTime()) {
        beforePage()
        val page =
            try {
                connection.call(ChangesMethod(EmailType, id, state, minOf(largest, left)))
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
