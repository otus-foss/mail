package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailObject
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Whether this email is a reaction to another, such as a 👍, which a list does not count as a
 * message and the Read view shows on the email it answers. Two formats exist: RFC 9078's
 * `text/plain` part with `Content-Disposition: reaction`, and Gmail's JSON part of type
 * [GMAIL_REACTION_TYPE]. Both answer one email by `In-Reply-To`. The email may hold nothing else,
 * apart from the plain and HTML stand-ins Gmail sends beside its part, so treating it as a
 * reaction hides no text or file.
 */
internal val EmailObject.isReaction: Boolean
    get() {
        val part = reactionPart ?: return false
        val others = (textBody.orEmpty() + attachments.orEmpty()).filter { it.partId != part.partId }
        val onlyReaction = if (part.isGmailReaction) others.none { it.isAttachedFile } else others.isEmpty()
        return reactionTarget != null && onlyReaction
    }

/** The Message-ID this reaction answers: its one `In-Reply-To` (RFC 9078, section 2). */
internal val EmailObject.reactionTarget: String?
    get() = inReplyTo?.singleOrNull()?.takeIf { it.isNotBlank() }

/** Whether this part holds a reaction, in either format, rather than a file or text to show. */
internal val EmailBodyPart.isReactionPart: Boolean
    get() = isGmailReaction || (disposition.equals(REACTION_DISPOSITION, ignoreCase = true) && mediaType == PLAIN_TYPE)

/**
 * The emoji this reaction sends, read from its part's value in `bodyValues`; empty when it takes
 * back an earlier reaction (RFC 9078, section 2); null when the value is missing or holds more
 * than a few emoji, as from a sender misusing the format to show text, so the email stays a message.
 */
internal fun EmailObject.reactionEmoji(): List<String>? {
    val part = reactionPart ?: return null
    val value = bodyValues[part.partId]?.takeUnless { it.isTruncated }?.value
    val text = if (part.isGmailReaction) value?.let(::gmailEmoji) else value
    val emoji =
        text
            ?.trim()
            ?.split(Regex("\\s+"))
            ?.filter { it.isNotEmpty() }
    return emoji?.takeIf { it.size <= MAX_EMOJI && it.all(::isOneEmoji) }
}

/** The reaction part; JMAP lists RFC 9078's in `textBody` as plain text, Gmail's in `attachments`. */
private val EmailObject.reactionPart: EmailBodyPart?
    get() = (textBody.orEmpty() + attachments.orEmpty()).firstOrNull { it.isReactionPart }

private val EmailBodyPart.isGmailReaction: Boolean
    get() = mediaType == GMAIL_REACTION_TYPE

/** A part other than plain or HTML text, which a list of attachments would name. */
private val EmailBodyPart.isAttachedFile: Boolean
    get() = mediaType != PLAIN_TYPE && mediaType != HTML_TYPE

private val EmailBodyPart.mediaType: String
    get() =
        type
            .orEmpty()
            .substringBefore(';')
            .trim()
            .lowercase()

/** Gmail's `{"emoji": "👍", "version": 1}`; only version 1 is defined. */
private fun gmailEmoji(json: String): String? =
    try {
        reactionJson.decodeFromString(GmailReaction.serializer(), json).takeIf { it.version == 1 }?.emoji
    } catch (expected: SerializationException) {
        null
    } catch (expected: IllegalArgumentException) {
        null
    }

@Serializable
private data class GmailReaction(
    val emoji: String,
    val version: Int,
)

private val reactionJson = Json { ignoreUnknownKeys = true }

private const val REACTION_DISPOSITION = "reaction"
private const val GMAIL_REACTION_TYPE = "text/vnd.google.email-reaction+json"
private const val PLAIN_TYPE = "text/plain"
private const val HTML_TYPE = "text/html"

/** RFC 9078 allows several emoji in one reaction; more than this reads as text. */
private const val MAX_EMOJI = 3
