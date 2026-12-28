package com.otusfoss.mail.feature.compose.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.core.jmap.JmapResponse
import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.SetResult
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.mail.core.mail.EmailAddress
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.IdentityObject
import com.otusfoss.mail.core.mail.IdentityType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.domain.SendFailure
import com.otusfoss.mail.core.messages.domain.SendTime
import com.otusfoss.mail.core.messages.domain.sendingAs
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject

/**
 * Submits the stored [copy] for [time], with the [envelope] a held or scheduled send carries, and
 * returns the submission's result. When the server's own update of the copy (RFC 8621, section
 * 7.5) fails, the copy would stay in Drafts as a draft, so the same patch is sent once more. The
 * message went either way, so a failed repair does not fail the send.
 */
internal suspend fun MailAccount.submitCopy(
    route: SendRoute,
    folder: String,
    copy: String,
    time: SendTime,
    envelope: JsonObject? = null,
): SetResult {
    lateinit var submitting: JmapCall<SetResult>
    val response = connection.send { submitting = call(submission(route, folder, copy, time, envelope)) }
    val submitted = response[submitting]
    if (submitted.createdId(SUBMISSION) != null && response.copyUpdateFailed(submitting)) {
        jmapCallOr(Unit) {
            connection.call(SetMethod(EmailType, id, update = mapOf(copy to route.filedPatch(folder, time))))
        }
    }
    return submitted
}

/** Whether the `Email/set` the server ran after [submitting] refused the copy or failed whole. */
private fun JmapResponse.copyUpdateFailed(submitting: JmapCall<*>): Boolean {
    val update = responses(submitting).drop(1).firstOrNull() ?: return false
    return update.name == "error" || (update.arguments["notUpdated"] as? JsonObject)?.isNotEmpty() == true
}

/** The identity that sends as [from], and the folders the sent copy moves between. */
internal suspend fun MailAccount.route(
    from: String,
    mailboxes: Mailboxes,
): SendRoute {
    lateinit var identities: JmapCall<GetResult<IdentityObject>>
    val identityGet = GetMethod(IdentityType, id, properties = listOf("id", "email", "replyTo"))
    // Fresh folders, so a Sent re-created on another client still gets the sent copy.
    val (folders, response) = mailboxes.sendFresh(this) { identities = call(identityGet) }
    val identity = response[identities].list.sendingAs(from) { it.email } ?: failSend(SendFailure.NoIdentity)
    return SendRoute(
        identityId = identity.id,
        drafts = folders.firstOrNull { it.role == MailboxRole.Drafts }?.id,
        sent = folders.firstOrNull { it.role == MailboxRole.Sent }?.id,
        scheduled = folders.scheduledFolder()?.id,
        adoptable = folders.adoptableScheduled(),
        replyTo = identity.replyTo.orEmpty(),
    )
}

/** This email with [addresses] as its Reply-To, when there are any. */
internal fun JsonObject.replyingTo(addresses: List<EmailAddress>): JsonObject {
    if (addresses.isEmpty()) return this
    val header = JmapJson.encodeToJsonElement(ListSerializer(EmailAddress.serializer()), addresses)
    return JsonObject(this + ("replyTo" to header))
}
