package com.otusfoss.mail.feature.compose.data

import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapResponse
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.QueryResult
import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.allOf
import com.otusfoss.core.jmap.filterCondition
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.core.jmap.jmapPatch
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.Keywords
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.MailboxType
import com.otusfoss.mail.core.mail.mayUse
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.HeldSend
import com.otusfoss.mail.core.messages.domain.SendTime
import com.otusfoss.mail.core.messages.domain.SentMessage
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Instant

/**
 * The folder scheduled mail waits in, the one with the `scheduled` role (IANA IMAP Mailbox Name
 * Attributes), which the sidebar and the Scheduled page show.
 */
internal fun List<MailFolder>.scheduledFolder(): MailFolder? = firstOrNull { it.role == MailboxRole.Scheduled }

/**
 * An empty top-level folder of the user's own named Scheduled, without a role, which Mail gives
 * the role rather than make a second folder of that name, which servers refuse. A folder that
 * holds mail stays the user's, so filing never moves mail Mail did not schedule.
 */
internal fun List<MailFolder>.adoptableScheduled(): String? =
    firstOrNull {
        it.role == null &&
            it.otherRole == null &&
            it.parentId == null &&
            it.sharedIn == null &&
            it.total == 0L &&
            it.name.equals(SCHEDULED_NAME, ignoreCase = true)
    }?.id

/**
 * Gives [adoptable] the `scheduled` role, or makes a Scheduled folder when there is none to
 * adopt; its id, or null when the server refused. It throws when the server cannot be reached.
 */
internal suspend fun MailAccount.makeScheduledFolder(adoptable: String?): String? {
    val role = buildJsonObject { put("role", MailboxRole.Scheduled.wire) }
    if (adoptable != null) {
        val adopted = connection.call(SetMethod(MailboxType, id, update = mapOf(adoptable to role)))
        return adoptable.takeIf { it in adopted.updated }
    }
    val folder = buildJsonObject { put("name", SCHEDULED_NAME) } + role
    return connection.call(SetMethod(MailboxType, id, create = mapOf(FOLDER to JsonObject(folder)))).createdId(FOLDER)
}

/** The send still waiting for [emailId], whose cancel makes it a draft in the Drafts among [folders]. */
internal suspend fun MailAccount.heldSend(
    emailId: String,
    folders: List<MailFolder>,
): HeldSend? {
    val pending = pendingSubmission(emailId) ?: return null
    val drafts = folders.firstOrNull { it.role == MailboxRole.Drafts }?.id
    return HeldSend(SentMessage(login.id, emailId, pending.id, drafts, pending.identityId), pending.at)
}

/**
 * Files scheduled mail by its submissions (RFC 8621, section 7), whichever client scheduled it.
 *
 * A copy whose send still waits for a time later than Undo holds mail, in [drafts] or [sent],
 * moves to [scheduled]: other clients often file it in Sent at once, and an older Mail left it in
 * Drafts. [makeFolder] gives the account a Scheduled folder for such a copy when it has none.
 *
 * A copy in [scheduled] without `$draft` leaves once its send is over: to [sent] when it went or
 * its submission is gone, and back to [drafts] as a draft when every send was canceled, as when
 * another client canceled it or making it a draft again failed. A copy with
 * `$draft` may be one Mail stored but has not submitted yet, so it stays. Keywords are read before
 * submissions, so a send that completes in between is not taken for one that is gone. A copy an
 * older Mail left in [drafts] without `$draft` goes to [sent] once sent, or becomes a draft again
 * once canceled.
 */
internal suspend fun MailAccount.fileScheduled(
    drafts: String?,
    scheduled: String?,
    sent: String,
    now: Instant,
    makeFolder: suspend () -> String?,
) {
    if (!mayUse(JmapCapability.SUBMISSION)) return
    val folders = SweptFolders(drafts, scheduled, sent)
    var unsentScheduled: JmapCall<QueryResult>? = null
    var unsentDrafts: JmapCall<QueryResult>? = null
    lateinit var pending: PendingCopies
    val most = connection.session().getBatch
    val response =
        connection.send {
            unsentScheduled = scheduled?.let { call(unsentIn(it)) }
            unsentDrafts = drafts?.let { call(unsentIn(it)) }
            pending = pendingCopies(id, most)
        }
    val inScheduled = unsentScheduled.idsIn(response)
    val inDrafts = unsentDrafts.idsIn(response)
    val states = sendStates((inScheduled + inDrafts).toList())
    val later = pending.scheduled(response, now) + laterScheduled(pending.next(response), most, now)
    val misfiled = folders.misfiled(later)
    val target = scheduled ?: misfiled.takeIf { it.isNotEmpty() }?.let { makeFolder() }
    val filed = target?.let { to -> misfiled.mapValues { (_, from) -> move(from, to) } }.orEmpty()
    // The states were read last, so a send that ended meanwhile goes where they say.
    val moves = filed + folders.ended(states, inScheduled, inDrafts)
    moves.entries.chunked(connection.session().setBatch).forEach { batch ->
        connection.call(SetMethod(EmailType, id, update = batch.associate { it.toPair() }))
    }
}

/**
 * The folder a copy waits in for its send at [time]: Scheduled for a scheduled one, made or adopted
 * when [route] has none, or else Drafts, or Sent. Null when the account has none of them.
 */
internal suspend fun MailAccount.folderFor(
    route: SendRoute,
    time: SendTime,
): String? {
    val scheduled =
        if (time is SendTime.Scheduled) {
            route.scheduled ?: jmapCallOr(null) { makeScheduledFolder(route.adoptable) }
        } else {
            null
        }
    return scheduled ?: route.drafts ?: route.sent
}

/** The folders [fileScheduled] moves copies between. */
private class SweptFolders(
    val drafts: String?,
    val scheduled: String?,
    val sent: String,
) {
    /** The folders among Drafts and Sent that each of [copies] should leave for Scheduled. */
    fun misfiled(copies: Map<String, Set<String>>): Map<String, List<String>> =
        copies
            .filterValues { scheduled == null || scheduled !in it }
            .mapValues { (_, boxes) -> boxes.filter { it == drafts || it == sent } }
            .filterValues { it.isNotEmpty() }

    /**
     * The changes to copies [inScheduled] and [inDrafts] whose send is over, by their [states];
     * none in Scheduled when [states] is null, since the server's answer may lack submissions.
     */
    fun ended(
        states: Map<String, SendState>?,
        inScheduled: Set<String>,
        inDrafts: Set<String>,
    ): Map<String, JsonObject> =
        buildMap {
            if (scheduled != null && states != null) {
                inScheduled.forEach { email ->
                    leaving(states[email] ?: SendState.Gone, scheduled)?.let { put(email, it) }
                }
            }
            if (drafts != null) {
                inDrafts.forEach { email -> leavingDrafts(states?.get(email), drafts)?.let { put(email, it) } }
            }
        }

    /** Where a copy in [scheduled] goes once its send is over; null while it waits. */
    private fun leaving(
        state: SendState,
        scheduled: String,
    ): JsonObject? =
        when (state) {
            SendState.Sent, SendState.Gone -> move(listOf(scheduled), sent)
            SendState.Canceled -> drafts?.let { move(listOf(scheduled), it, draft = true) } ?: DRAFT_AGAIN
            SendState.Pending -> null
        }

    /** What happens to a copy an older Mail left in [drafts] without `$draft`, by its [state]. */
    private fun leavingDrafts(
        state: SendState?,
        drafts: String,
    ): JsonObject? =
        when (state) {
            SendState.Sent -> move(listOf(drafts), sent)
            SendState.Canceled -> DRAFT_AGAIN
            else -> null
        }
}

/** The query for the emails in [folder] without `$draft`. */
private fun MailAccount.unsentIn(folder: String) =
    QueryMethod(
        EmailType,
        id,
        allOf(
            filterCondition("inMailbox", JsonPrimitive(folder)),
            filterCondition("notKeyword", JsonPrimitive(Keywords.DRAFT)),
        ),
    )

private fun JmapCall<QueryResult>?.idsIn(response: JmapResponse): Set<String> =
    this?.let { response[it].ids.toSet() }.orEmpty()

/** Moves an email from [from] to [to], and makes it a draft again when [draft] is true. */
private fun move(
    from: List<String>,
    to: String,
    draft: Boolean = false,
): JsonObject =
    jmapPatch {
        from.forEach { remove("mailboxIds", it) }
        set(JsonPrimitive(true), "mailboxIds", to)
        if (draft) set(JsonPrimitive(true), "keywords", Keywords.DRAFT)
    }

/** Makes a copy whose send was canceled a draft where it is, without a Drafts folder to go to. */
private val DRAFT_AGAIN = jmapPatch { set(JsonPrimitive(true), "keywords", Keywords.DRAFT) }

private const val SCHEDULED_NAME = "Scheduled"

private const val FOLDER = "scheduled"
