package com.otusfoss.mail.feature.compose.data

import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.SetError
import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.jmapPatch
import com.otusfoss.core.json.types.toUtcDateSeconds
import com.otusfoss.mail.core.mail.EmailAddress
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.mail.EmailSubmissionType
import com.otusfoss.mail.core.mail.Keywords
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.mail.toMailFailure
import com.otusfoss.mail.core.messages.domain.AnsweredMessage
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.SendException
import com.otusfoss.mail.core.messages.domain.SendFailure
import com.otusfoss.mail.core.messages.domain.SendTime
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.time.Instant

/**
 * The identity a message is sent as, and the account's Drafts, Sent, and Scheduled folders when it
 * has them, with the folder that can become Scheduled when it has none (see [adoptableScheduled]).
 */
internal data class SendRoute(
    val identityId: String,
    val drafts: String?,
    val sent: String?,
    val scheduled: String? = null,
    val adoptable: String? = null,
    /** The identity's own Reply-To, which each message sent as it carries (RFC 8621, section 6). */
    val replyTo: List<EmailAddress> = emptyList(),
) {
    /**
     * The patch that files the sent copy, stored in [folder]: it leaves Drafts for Sent and loses
     * `$draft`. Without a Sent folder the copy stays where it is.
     */
    fun sentPatch(folder: String): JsonObject =
        jmapPatch {
            if (sent != null && sent != folder) {
                remove("mailboxIds", folder)
                set(JsonPrimitive(true), "mailboxIds", sent)
            }
            remove("keywords", Keywords.DRAFT)
        }
}

/** The patch for a held copy: it stays where it was stored and only loses `$draft`. */
internal fun SendRoute.heldPatch(): JsonObject = jmapPatch { remove("keywords", Keywords.DRAFT) }

/** The patch that files a copy stored in [folder] once it is submitted for [time]. */
internal fun SendRoute.filedPatch(
    folder: String,
    time: SendTime,
): JsonObject = if (time is SendTime.Scheduled) heldPatch() else sentPatch(folder)

/**
 * The envelope that holds a draft until [at] (RFC 4865 HOLDUNTIL), from its From address to every
 * recipient. An explicit envelope is needed to carry the parameter.
 */
internal fun Draft.heldEnvelope(at: Instant): JsonObject =
    buildJsonObject {
        putJsonObject("mailFrom") {
            put("email", from?.address.orEmpty())
            putJsonObject("parameters") { put("HOLDUNTIL", at.toUtcDateSeconds()) }
        }
        putJsonArray("rcptTo") {
            (to + cc + bcc)
                .distinctBy {
                    EmailAddressKey(
                        it.address,
                    )
                }.forEach { addJsonObject { put("email", it.address) } }
        }
    }

internal val AnsweredMessage.keyword: String
    get() = if (forwarded) Keywords.FORWARDED else Keywords.ANSWERED

internal fun failSend(failure: SendFailure): Nothing = throw SendException(failure)

/** Error types from RFC 8621, section 7.5, and the standard ones from RFC 8620, section 5.3. */
internal fun SetError.toSendFailure(): SendFailure =
    namedFailure(type)
        ?: if (type in SERVER_TROUBLE) SendFailure.Mail(MailFailure.ServerProblem) else SendFailure.Refused

internal fun JmapException.toSendFailure(): SendFailure =
    if (this is JmapException.MethodError) {
        namedFailure(type) ?: SendFailure.Mail(MailFailure.ServerProblem)
    } else {
        // The outbox takes any other failure as one that may have sent, so the rest stay server problems.
        SendFailure.Mail(
            toMailFailure().takeIf { it == MailFailure.NotPermitted || it == MailFailure.Unreachable }
                ?: MailFailure.ServerProblem,
        )
    }

private fun namedFailure(type: String): SendFailure? =
    when (type) {
        "noRecipients", "invalidRecipients" -> SendFailure.Recipients
        "tooManyRecipients" -> SendFailure.TooManyRecipients
        "tooLarge" -> SendFailure.TooLarge
        "cannotUnsend" -> SendFailure.CannotUnsend
        in FORBIDDEN -> SendFailure.Mail(MailFailure.NotPermitted)
        else -> null
    }

/** Method errors some servers also give for one object. They say nothing clear about it (RFC 8620, section 3.6.2). */
private val SERVER_TROUBLE = setOf("serverFail", "serverUnavailable", "serverPartialFail")

private val FORBIDDEN = setOf("forbidden", "forbiddenFrom", "forbiddenMailFrom", "forbiddenToSend")

/** The envelope this draft's submission for [time] carries: one with the time of a held or scheduled send. */
internal fun Draft.envelope(time: SendTime): JsonObject? =
    when (time) {
        SendTime.Now -> null
        is SendTime.Held -> heldEnvelope(time.at)
        is SendTime.Scheduled -> heldEnvelope(time.at)
    }

/**
 * The submission of the stored [copy] in [folder], with the [envelope] of a held or scheduled
 * one. A scheduled copy stays in [folder], only losing `$draft`, since the server sends it much
 * later, and Mail moves it to Sent once it went; any other moves at once.
 */
internal fun MailAccount.submission(
    route: SendRoute,
    folder: String,
    copy: String,
    time: SendTime,
    envelope: JsonObject?,
) = SetMethod(
    EmailSubmissionType,
    id,
    create =
        mapOf(
            SUBMISSION to
                buildJsonObject {
                    put("emailId", copy)
                    put("identityId", route.identityId)
                    if (envelope != null) put("envelope", envelope)
                },
        ),
    extra =
        mapOf(
            "onSuccessUpdateEmail" to
                buildJsonObject {
                    put("#$SUBMISSION", route.filedPatch(folder, time))
                },
        ),
)

/**
 * This email dated [at], when a scheduled send goes: its arrival in the account and its Date
 * header, so lists show and sort it by that time and recipients see it too.
 */
internal fun JsonObject.sendingAt(at: Instant): JsonObject {
    val date = JsonPrimitive(at.toUtcDateSeconds())
    return JsonObject(this + mapOf("receivedAt" to date, "sentAt" to date))
}

/** The creation id of a send's submission. */
internal const val SUBMISSION = "send"
