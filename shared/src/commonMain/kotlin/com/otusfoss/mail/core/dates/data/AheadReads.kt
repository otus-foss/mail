package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.mail.core.dates.domain.countsForDates
import com.otusfoss.mail.core.dates.domain.listSubjectMayGiveDates
import com.otusfoss.mail.core.mail.ENVELOPE_PROPERTIES
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.LIST_ID_PROPERTY
import com.otusfoss.mail.core.mail.LIST_UNSUBSCRIBE_PROPERTY
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.received
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.BODY_ARGUMENTS
import com.otusfoss.mail.core.messages.data.BODY_PROPERTIES
import com.otusfoss.mail.core.messages.data.MailRead
import com.otusfoss.mail.core.messages.data.PlacedMail
import com.otusfoss.mail.core.messages.data.boxes
import com.otusfoss.mail.core.messages.data.emailStateNow
import com.otusfoss.mail.core.messages.data.isUnreadableAnswer
import com.otusfoss.mail.core.messages.data.readTogetherOrAlone
import com.otusfoss.mail.core.messages.data.sendPlaced
import com.otusfoss.mail.core.messages.data.textFitsAhead
import com.otusfoss.mail.core.messages.data.verifiedDomain
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.displayLine
import com.otusfoss.mail.core.messages.domain.isForward
import com.otusfoss.mail.core.messages.domain.messageFoldersById
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Instant

/** What the envelope of a mail says: when it came, and whether its body is worth reading. */
internal class Envelope(
    val received: Instant?,
    val wanted: Boolean,
)

/**
 * Which mail not yet on the device is worth reading for its dates: from a sender that [site], the
 * user's server, verified, received [after] then, in a folder that counts, with little text.
 */
internal class AheadRules(
    private val site: String,
    private val after: Instant,
    private val trackForwards: Boolean,
) {
    fun mayHoldDates(
        email: EmailObject,
        placed: PlacedMail,
        folders: Map<String, MessageFolder>,
    ): Boolean {
        val received = email.received ?: return false
        return received >= after &&
            email.verifiedDomain(site) != null &&
            placed.knows(email) &&
            countsForDates(email.boxes, folders) &&
            subjectAllows(email) &&
            textFitsAhead(email.textBody.orEmpty(), email.htmlBody.orEmpty())
    }

    /** A forward gives nothing unless forwards count, and a list's mail only under some subjects. */
    private fun subjectAllows(email: EmailObject): Boolean {
        val subject = email.subject.orEmpty()
        // The finder reads the subject as it is shown.
        return (trackForwards || !subject.isForward) &&
            (!email.fromList || listSubjectMayGiveDates(subject.displayLine()))
    }
}

/** The envelopes of [ids] under [rules], with the sizes of their text, in one request. */
internal suspend fun MailAccount.envelopes(
    mailboxes: Mailboxes,
    ids: List<String>,
    rules: AheadRules,
): Map<String, Envelope> {
    val get = GetMethod(EmailType, id, JmapIds.Of(ids), AHEAD_PROPERTIES, SIZE_ARGUMENTS)
    val placed = mailboxes.sendPlaced(this, get)
    val folders = placed.folders.messageFoldersById()
    return placed.emails.associate { it.id to Envelope(it.received, rules.mayHoldDates(it, placed, folders)) }
}

/** The bodies of [ids] as the device keeps one, in one request; nothing is saved. */
internal suspend fun MailAccount.bodies(ids: List<String>): Map<String, EmailObject> =
    connection
        .call(GetMethod(EmailType, id, JmapIds.Of(ids), BODY_PROPERTIES, BODY_ARGUMENTS))
        .list
        .associateBy { it.id }

/** Asks the server for something small, which throws when it answers nothing now. */
internal suspend fun MailAccount.answering() {
    connection.call(emailStateNow(id))
}

/**
 * [readTogetherOrAlone] where one broken mail can also fail the request: with `serverFail`, an HTTP
 * error, or an answer that never comes. A server that is down fails the same way, so such a failure
 * counts against a mail only while the server still answers something else. Otherwise this throws.
 */
internal suspend fun <T> MailAccount.readWhileAnswering(
    ids: List<String>,
    read: suspend (List<String>) -> Map<String, T>,
): MailRead<T> {
    val result = readTogetherOrAlone(ids, ::mayBeOneMails, ::answering, read)
    if (result.unreadable.isNotEmpty()) answering()
    return result
}

/**
 * Whether one mail of the request may have caused [error]. A refused sign-in (401, 403) has types
 * of its own, and 429 asks for fewer requests, so asking one by one would be wrong there.
 */
internal fun mayBeOneMails(error: JmapException): Boolean =
    isUnreadableAnswer(error) ||
        error is JmapException.Unreachable ||
        (error is JmapException.RequestFailed && error.status != TOO_MANY_REQUESTS) ||
        (error is JmapException.MethodError && error.type == "serverFail")

private const val TOO_MANY_REQUESTS = 429

private val AHEAD_PROPERTIES =
    ENVELOPE_PROPERTIES + listOf("subject", LIST_ID_PROPERTY, LIST_UNSUBSCRIBE_PROPERTY, "textBody", "htmlBody")

private val SIZE_ARGUMENTS = mapOf("bodyProperties" to JsonArray(listOf("partId", "type", "size").map(::JsonPrimitive)))
