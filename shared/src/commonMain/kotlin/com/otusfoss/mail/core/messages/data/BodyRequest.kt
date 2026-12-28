package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.mail.AUTHENTICATION_RESULTS_PROPERTY
import com.otusfoss.mail.core.mail.DELIVERED_TO_PROPERTY
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.LIST_ID_PROPERTY
import com.otusfoss.mail.core.mail.LIST_UNSUBSCRIBE_POST_PROPERTY
import com.otusfoss.mail.core.mail.LIST_UNSUBSCRIBE_PROPERTY
import com.otusfoss.mail.core.mail.ORIGINAL_TO_PROPERTY
import com.otusfoss.mail.core.mail.RECEIVED_PROPERTY
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** The longest body part asked of the server, which the Read view shows no more of. */
private const val MAX_BODY_BYTES = 1_000_000

/**
 * The `Email/get` properties of a body as the device keeps it. Whatever reads a body ahead asks for
 * the same, so a mail reads alike however its body came.
 */
internal val BODY_PROPERTIES =
    listOf(
        "id",
        "receivedAt",
        "subject",
        // With the fields below, a saved body tells who sent it.
        "from",
        // A reply to a page of a long conversation takes them from here.
        "messageId",
        "references",
        AUTHENTICATION_RESULTS_PROPERTY,
        RECEIVED_PROPERTY,
        "textBody",
        "htmlBody",
        "bodyValues",
        "attachments",
        LIST_UNSUBSCRIBE_PROPERTY,
        LIST_UNSUBSCRIBE_POST_PROPERTY,
        LIST_ID_PROPERTY,
        DELIVERED_TO_PROPERTY,
        ORIGINAL_TO_PROPERTY,
    )

/**
 * Each part's `type` tells an HTML part from a plain one; the rest name and fetch files. Values
 * come for the two bodies alone, since asking for all of them brings every attached text file too.
 */
internal val BODY_ARGUMENTS =
    mapOf(
        "bodyProperties" to
            JsonArray(
                listOf("partId", "type", "blobId", "size", "name", "cid", "disposition").map(::JsonPrimitive),
            ),
        "fetchTextBodyValues" to JsonPrimitive(true),
        "fetchHTMLBodyValues" to JsonPrimitive(true),
        "maxBodyValueBytes" to JsonPrimitive(MAX_BODY_BYTES),
    )

/**
 * Whether the text of these body parts is small enough to come ahead of the mail's opening. Only
 * text costs anything, since a body comes without the bytes of images and files. A part that serves
 * as both the plain and the HTML body counts once, and mail without text has nothing to bring.
 */
internal fun textFitsAhead(
    textBody: List<EmailBodyPart>,
    htmlBody: List<EmailBodyPart>,
): Boolean =
    (textBody + htmlBody)
        .filter { it.type.orEmpty().startsWith("text/", ignoreCase = true) }
        .distinctBy { it.partId }
        .sumOf { it.size } in 1..MAX_AHEAD_TEXT_BYTES

/** The most text that comes ahead for one message; most mail holds far less. */
private const val MAX_AHEAD_TEXT_BYTES = 256_000L
