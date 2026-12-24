package com.otusfoss.mail.core.mail

import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapType
import com.otusfoss.core.json.types.toUtcDateOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.time.Instant

/** Mailbox objects (RFC 8621, section 2). */
val MailboxType: JmapType<MailboxObject> = JmapType("Mailbox", JmapCapability.MAIL, MailboxObject.serializer())

/** Email objects (RFC 8621, section 4). */
val EmailType: JmapType<EmailObject> = JmapType("Email", JmapCapability.MAIL, EmailObject.serializer())

/** Only the mailboxes of each Email, for callers that need nothing else. */
val EmailFoldersType: JmapType<EmailFolders> = JmapType("Email", JmapCapability.MAIL, EmailFolders.serializer())

/** Identities an account may send as (RFC 8621, section 6). */
val IdentityType: JmapType<IdentityObject> =
    JmapType("Identity", JmapCapability.SUBMISSION, IdentityObject.serializer())

/** Submissions that send an Email (RFC 8621, section 7). Mail only creates them, so their objects stay JSON. */
val EmailSubmissionType: JmapType<JsonObject> =
    JmapType("EmailSubmission", JmapCapability.SUBMISSION, JsonObject.serializer())

/** The account's one vacation reply (RFC 8621, section 8). */
val VacationResponseType: JmapType<VacationResponseObject> =
    JmapType("VacationResponse", JmapCapability.VACATION_RESPONSE, VacationResponseObject.serializer())

/**
 * Email properties the inbox requests for each row (RFC 8621, section 4.1). Recipients and ids let
 * a reply quote and thread. The list shows `preview`; an open message loads its body separately.
 * The list headers tell newsletters apart, and with [CATEGORY_HEADER_PROPERTIES] sort the Inbox's
 * categories; see docs/categories.md.
 */
val EMAIL_PROPERTIES =
    listOf(
        "id",
        "threadId",
        "mailboxIds",
        "keywords",
        "from",
        "replyTo",
        "to",
        "cc",
        "bcc",
        "messageId",
        "references",
        "subject",
        "receivedAt",
        "preview",
        "hasAttachment",
        "attachments",
        LIST_ID_PROPERTY,
        LIST_UNSUBSCRIBE_PROPERTY,
        AUTHENTICATION_RESULTS_PROPERTY,
    ) + CATEGORY_HEADER_PROPERTIES

/**
 * The Email properties that tell where a mail is, who sent it, and when it came, which the
 * background reads before it asks for any body.
 */
val ENVELOPE_PROPERTIES =
    listOf("id", "mailboxIds", "keywords", "from", "receivedAt", AUTHENTICATION_RESULTS_PROPERTY)

/** The Email properties [EmailFolders] reads. */
val EMAIL_FOLDERS_PROPERTIES = listOf("id", "mailboxIds")

/** Mailbox properties folders request (RFC 8621, section 2). */
val MAILBOX_PROPERTIES =
    listOf("id", "name", "parentId", "role", "sortOrder", "totalEmails", "unreadEmails", "myRights")

@Serializable
data class MailboxObject(
    val id: String,
    val name: String = "",
    val parentId: String? = null,
    val role: String? = null,
    val sortOrder: Long = 0,
    val totalEmails: Long = 0,
    val unreadEmails: Long = 0,
    val myRights: MailboxRights = MailboxRights(),
)

/** What the user may do with a mailbox (RFC 8621, section 2). Missing rights read as allowed; the server decides. */
@Serializable
data class MailboxRights(
    val mayAddItems: Boolean = true,
    val mayRemoveItems: Boolean = true,
    val maySetSeen: Boolean = true,
    val maySetKeywords: Boolean = true,
    val mayCreateChild: Boolean = true,
    val mayRename: Boolean = true,
    val mayDelete: Boolean = true,
)

/** The mail account capability's limits (RFC 8621, section 1.3.1). */
@Serializable
data class MailCapability(
    val mayCreateTopLevelMailbox: Boolean = true,
    val maxMailboxDepth: Long? = null,
    val maxSizeMailboxName: Long? = null,
    val maxMailboxesPerEmail: Long? = null,
)

/**
 * The submission account capability (RFC 8621, section 1.3.2): how many seconds ahead a send may
 * be held, and the SMTP extensions the server offers, by name.
 */
@Serializable
data class SubmissionCapability(
    val maxDelayedSend: Long = 0,
    val submissionExtensions: Map<String, JsonElement> = emptyMap(),
)

@Serializable
data class EmailObject(
    val id: String,
    val threadId: String = "",
    val mailboxIds: Map<String, Boolean> = emptyMap(),
    val keywords: Map<String, Boolean> = emptyMap(),
    val from: List<EmailAddress>? = null,
    val replyTo: List<EmailAddress>? = null,
    val to: List<EmailAddress>? = null,
    val cc: List<EmailAddress>? = null,
    val messageId: List<String>? = null,
    val references: List<String>? = null,
    val subject: String? = null,
    val receivedAt: String,
    val preview: String = "",
    val hasAttachment: Boolean = false,
    val attachments: List<EmailBodyPart>? = null,
    val textBody: List<EmailBodyPart>? = null,
    /** The parts to show as HTML, which may include plain parts (RFC 8621, section 4.1.4). */
    val htmlBody: List<EmailBodyPart>? = null,
    val bodyValues: Map<String, EmailBodyValue> = emptyMap(),
    val bcc: List<EmailAddress>? = null,
    /** The raw message's size in octets. */
    val size: Long = 0,
    /** Every header field, raw and in message order, for View details. */
    val headers: List<EmailHeader>? = null,
    /** The `List-Unsubscribe` addresses (RFC 2369), parsed by the server (RFC 8621, section 4.1.2.6). */
    @SerialName(LIST_UNSUBSCRIBE_PROPERTY)
    val listUnsubscribe: List<String>? = null,
    /** `List-Unsubscribe=One-Click` when the list takes the RFC 8058 one-click POST. */
    @SerialName(LIST_UNSUBSCRIBE_POST_PROPERTY)
    val listUnsubscribePost: String? = null,
    /** The list's name and id, such as `Weekly digest <weekly.example.org>` (RFC 2919). */
    @SerialName(LIST_ID_PROPERTY)
    val listId: String? = null,
    /** Every `Delivered-To` header's addresses, which name the mailbox a Bcc'd list reached. */
    @SerialName(DELIVERED_TO_PROPERTY)
    val deliveredTo: List<List<EmailAddress>?>? = null,
    /** Every `X-Original-To` header's addresses, which some servers write in place of `Delivered-To`. */
    @SerialName(ORIGINAL_TO_PROPERTY)
    val originalTo: List<List<EmailAddress>?>? = null,
    /** Every `Authentication-Results` field (RFC 8601), raw and topmost first, which tell a DMARC pass. */
    @SerialName(AUTHENTICATION_RESULTS_PROPERTY)
    val authenticationResults: List<String>? = null,
    /** The automation and bulk headers the Inbox's categories read. */
    @SerialName(LIST_POST_PROPERTY)
    val listPost: String? = null,
    @SerialName(PRECEDENCE_PROPERTY)
    val precedence: String? = null,
    @SerialName(AUTO_SUBMITTED_PROPERTY)
    val autoSubmitted: String? = null,
    @SerialName(FEEDBACK_ID_PROPERTY)
    val feedbackId: String? = null,
    @SerialName(MAILCHIMP_PROPERTY)
    val mailchimp: String? = null,
    @SerialName(SENDGRID_PROPERTY)
    val sendGrid: String? = null,
    @SerialName(AMAZON_SES_PROPERTY)
    val amazonSes: String? = null,
    @SerialName(MAILGUN_PROPERTY)
    val mailgun: String? = null,
    @SerialName(CSA_PROPERTY)
    val certifiedSender: String? = null,
    @SerialName(GITHUB_PROPERTY)
    val githubReason: String? = null,
    @SerialName(GITLAB_PROPERTY)
    val gitlabProject: String? = null,
    @SerialName(GITEA_PROPERTY)
    val giteaReason: String? = null,
    @SerialName(FORGEJO_PROPERTY)
    val forgejoReason: String? = null,
    /** The Message-IDs of the messages this one answers. */
    val inReplyTo: List<String>? = null,
    /** The whole message's media type, raw, such as `multipart/report` for a delivery report. */
    @SerialName(CONTENT_TYPE_PROPERTY)
    val contentType: String? = null,
    /** Where failure notices go, raw; `<>` on a message that is itself such a notice. */
    @SerialName(RETURN_PATH_PROPERTY)
    val returnPath: String? = null,
) {
    /**
     * When this email arrived, the one reading of its [receivedAt] (section 4.1.2.1) every feature
     * uses; null when the server sent something that is not a date. A list row asks for it several
     * times, so it is read once.
     */
    internal val received: Instant? by lazy(LazyThreadSafetyMode.PUBLICATION) { receivedAt.toUtcDateOrNull() }

    /** Whether a mailing list or newsletter sent it. */
    val fromList: Boolean
        get() = listId != null || !listUnsubscribe.isNullOrEmpty()

    /**
     * The addresses the user's server delivered it to, from the topmost `Delivered-To` and
     * `X-Original-To`. Only the topmost of each header comes from that server; a sender can write
     * more below it to learn which aliases belong together.
     */
    val deliveredAddresses: List<String>
        get() =
            (deliveredTo?.firstOrNull().orEmpty() + originalTo?.firstOrNull().orEmpty())
                .map { it.email.trim() }
                .filter { it.isNotEmpty() }
                .distinct()

    /**
     * The To and Cc addresses with the [deliveredAddresses], which name the user's own address for
     * Bcc and list mail. Complete only on an email that was asked for [DELIVERY_PROPERTIES].
     */
    val alertRecipients: List<String>
        get() = (to.orEmpty() + cc.orEmpty()).map { it.email } + deliveredAddresses
}

/** The `Email/get` properties that read a mailing list's headers, which mark newsletters. */
const val LIST_ID_PROPERTY = "header:List-Id:asText"
const val AUTHENTICATION_RESULTS_PROPERTY = "header:Authentication-Results:asRaw:all"
const val LIST_UNSUBSCRIBE_PROPERTY = "header:List-Unsubscribe:asURLs"
const val LIST_UNSUBSCRIBE_POST_PROPERTY = "header:List-Unsubscribe-Post:asText"

/** The `Email/get` properties that read the delivery headers behind [EmailObject.deliveredAddresses]. */
const val DELIVERED_TO_PROPERTY = "header:Delivered-To:asAddresses:all"
const val ORIGINAL_TO_PROPERTY = "header:X-Original-To:asAddresses:all"
val DELIVERY_PROPERTIES = listOf(DELIVERED_TO_PROPERTY, ORIGINAL_TO_PROPERTY)

/** The `Email/get` properties that, beside `Auto-Submitted`, tell automatic mail by [EmailObject.isAutomatic]. */
const val CONTENT_TYPE_PROPERTY = "header:Content-Type:asRaw"
const val RETURN_PATH_PROPERTY = "header:Return-Path:asRaw"

/** One header field as the message has it (RFC 8621, section 4.1.3). */
@Serializable
data class EmailHeader(
    val name: String = "",
    val value: String = "",
)

/** The mailboxes an Email is in, without its other properties. */
@Serializable
data class EmailFolders(
    val id: String,
    val mailboxIds: Map<String, Boolean> = emptyMap(),
)

@Serializable
data class EmailAddress(
    val name: String? = null,
    val email: String = "",
)

@Serializable
data class EmailBodyPart(
    val partId: String? = null,
    val name: String? = null,
    /** The media type, such as `text/html`, which a body may be when it has no plain alternative. */
    val type: String? = null,
    val blobId: String? = null,
    /** The decoded size in octets. */
    val size: Long = 0,
    /** The Content-Id without angle brackets, which HTML refers to as `cid:` (RFC 2392). */
    val cid: String? = null,
    /** `inline` or `attachment`, from the Content-Disposition header. */
    val disposition: String? = null,
)

/** A part's decoded text; [isTruncated] when it is longer than the request's `maxBodyValueBytes`. */
@Serializable
data class EmailBodyValue(
    val value: String = "",
    val isTruncated: Boolean = false,
)

@Serializable
data class IdentityObject(
    val id: String,
    val name: String = "",
    val email: String = "",
    val textSignature: String = "",
    val htmlSignature: String = "",
)

/** The dates are UTC and the server replies from [fromDate] until just before [toDate]; null leaves a side open. */
@Serializable
data class VacationResponseObject(
    val isEnabled: Boolean = false,
    val fromDate: String? = null,
    val toDate: String? = null,
    val textBody: String? = null,
    val htmlBody: String? = null,
)
