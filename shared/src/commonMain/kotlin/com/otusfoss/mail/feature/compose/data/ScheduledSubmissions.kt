package com.otusfoss.mail.feature.compose.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.JmapRequestBuilder
import com.otusfoss.core.jmap.JmapResponse
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.QueryResult
import com.otusfoss.core.jmap.allOf
import com.otusfoss.core.jmap.filterCondition
import com.otusfoss.core.jmap.getFound
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailSubmissionType
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.Keywords
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.messages.data.boxes
import com.otusfoss.mail.core.messages.domain.SERVER_SPARE
import com.otusfoss.mail.core.settings.domain.UNDO_SEND_CHOICES
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Pending [submissions] and the [copies] they send, called in one request; see [pendingCopies]. */
internal class PendingCopies(
    private val pending: JmapCall<QueryResult>,
    private val from: Int,
    private val most: Int,
    private val submissions: JmapCall<GetResult<JsonObject>>,
    private val copies: JmapCall<GetResult<EmailObject>>,
) {
    /**
     * The mailboxes of each copy, by email id, whose submission goes later than [now] plus
     * [UNDO_HOLD], so a send Mail holds for Undo does not count. A copy still marked `$draft`, as
     * another client may leave it, stays a draft.
     */
    fun scheduled(
        response: JmapResponse,
        now: Instant,
    ): Map<String, Set<String>> {
        val later =
            response[submissions]
                .list
                .filter { submission -> submission.instant("sendAt")?.let { it > now + UNDO_HOLD } == true }
                .mapNotNull { it.text("emailId") }
                .toSet()
        return response[copies]
            .list
            .filter { it.id in later && Keywords.DRAFT !in it.keywords }
            .associate { it.id to it.boxes }
    }

    /** The submissions on this page. */
    fun ids(response: JmapResponse): List<String> = response[pending].ids

    /** Where the next page of submissions starts; null when this one was the last. */
    fun next(response: JmapResponse): Int? {
        val page = response[pending]
        val full = page.ids.size >= (page.limit ?: most.toLong())
        return (from + page.ids.size).takeIf { full && page.ids.isNotEmpty() }
    }
}

/**
 * Calls for the submissions of [accountId] that are pending (RFC 8621, section 7) and the copies
 * they send, at most [most] of them, the server's `maxObjectsInGet`, from position [from] on.
 */
internal fun JmapRequestBuilder.pendingCopies(
    accountId: String,
    most: Int,
    from: Int = 0,
): PendingCopies {
    val pending =
        call(
            QueryMethod(
                EmailSubmissionType,
                accountId,
                filterCondition("undoStatus", JsonPrimitive(PENDING)),
                limit = most,
                extra = if (from == 0) emptyMap() else mapOf("position" to JsonPrimitive(from)),
            ),
        )
    val submissions = getFound(pending, EmailSubmissionType, listOf("emailId", "sendAt"))
    val copies = JmapIds.Result(submissions.resultOf("/list/*/emailId"))
    return PendingCopies(
        pending,
        from,
        most,
        submissions,
        call(GetMethod(EmailType, accountId, copies, listOf("id", "mailboxIds", "keywords", "receivedAt"))),
    )
}

/** [PendingCopies.scheduled] of the pages after the first, which starts [from]; none when null. */
internal suspend fun MailAccount.laterScheduled(
    from: Int?,
    most: Int,
    now: Instant,
): Map<String, Set<String>> {
    val found = mutableMapOf<String, Set<String>>()
    val read = mutableSetOf<String>()
    var next = from
    while (next != null) {
        val at = next
        lateinit var page: PendingCopies
        val response = connection.send { page = pendingCopies(id, most, at) }
        found += page.scheduled(response, now)
        // A server that ignores the position repeats its rows, so a page without a new one ends the list.
        val isNew = read.addAll(page.ids(response))
        next = page.next(response).takeIf { isNew }
    }
    return found
}

/** What became of a copy's send, by its submissions; the first that fits wins. */
internal enum class SendState {
    /** A submission still waits to go. */
    Pending,

    /** A submission went (`undoStatus` `final`). */
    Sent,

    /** Every submission was canceled. */
    Canceled,

    /** The server keeps no submission of it, as when it destroyed one that went. */
    Gone,
}

/**
 * The [SendState] of each of [emailIds] that has a submission, from all of them, canceled ones
 * too; an email left out has none. Null when the server cut the answer short at its limit, so a
 * missing email may still have one.
 */
internal suspend fun MailAccount.sendStates(emailIds: List<String>): Map<String, SendState>? {
    if (emailIds.isEmpty()) return emptyMap()
    val most = connection.session().getBatch
    // Half as many emails as one get takes, since an email may have more than one submission.
    val pages = emailIds.chunked(maxOf(most / 2, 1)).map { statesOf(it, most) }
    return pages
        .filterNotNull()
        .takeIf { it.size == pages.size }
        ?.fold(emptyMap()) { all, states -> all + states }
}

private suspend fun MailAccount.statesOf(
    emailIds: List<String>,
    most: Int,
): Map<String, SendState>? {
    lateinit var found: JmapCall<QueryResult>
    lateinit var submissions: JmapCall<GetResult<JsonObject>>
    val response =
        connection.send {
            found =
                call(
                    QueryMethod(
                        EmailSubmissionType,
                        id,
                        filterCondition("emailIds", JsonArray(emailIds.map(::JsonPrimitive))),
                        limit = most,
                    ),
                )
            submissions = getFound(found, EmailSubmissionType, listOf("emailId", "undoStatus"))
        }
    val query = response[found]
    // This query names a limit, so the server only says one when it applied another.
    val cutShort = query.ids.size >= (query.limit ?: most.toLong())
    return response[submissions]
        .list
        .mapNotNull { submission ->
            val email = submission.text("emailId")?.takeIf { it in emailIds }
            val state = UNDO_STATES[submission.text("undoStatus")]
            if (email != null && state != null) email to state else null
        }.groupBy({ it.first }, { it.second })
        .mapValues { (_, states) -> states.min() }
        .takeUnless { cutShort }
}

/** The submission of [emailId] the server still holds, with its identity and when it goes; null when none waits. */
internal suspend fun MailAccount.pendingSubmission(emailId: String): PendingSubmission? {
    lateinit var waiting: JmapCall<QueryResult>
    lateinit var submissions: JmapCall<GetResult<JsonObject>>
    val response =
        connection.send {
            waiting =
                call(
                    QueryMethod(
                        EmailSubmissionType,
                        id,
                        allOf(
                            filterCondition("emailIds", JsonArray(listOf(JsonPrimitive(emailId)))),
                            filterCondition("undoStatus", JsonPrimitive(PENDING)),
                        ),
                        limit = 1,
                    ),
                )
            submissions = getFound(waiting, EmailSubmissionType, listOf("id", "identityId", "sendAt"))
        }
    val submission = response[submissions].list.firstOrNull()
    val id = submission?.text("id")
    val at = submission?.instant("sendAt")
    return if (id != null && at != null) PendingSubmission(id, submission.text("identityId").orEmpty(), at) else null
}

private fun JsonObject.text(name: String): String? = this[name]?.jsonPrimitive?.contentOrNull

private fun JsonObject.instant(name: String): Instant? =
    text(name)?.let {
        runCatching { Instant.parse(it) }.getOrNull()
    }

/** A held submission [id], sent as [identityId] at [at]. */
internal data class PendingSubmission(
    val id: String,
    val identityId: String,
    val at: Instant,
)

private val UNDO_STATES =
    mapOf(
        PENDING to SendState.Pending,
        "final" to SendState.Sent,
        "canceled" to SendState.Canceled,
    )

private val CLOCK_SLACK = 30.seconds

/**
 * Longer than any send Mail holds for Undo, with slack for another device's clock and for servers
 * that round the hold up: a send scheduled from elsewhere for less than this stays in Sent.
 */
private val UNDO_HOLD = UNDO_SEND_CHOICES.max().seconds + SERVER_SPARE + CLOCK_SLACK
