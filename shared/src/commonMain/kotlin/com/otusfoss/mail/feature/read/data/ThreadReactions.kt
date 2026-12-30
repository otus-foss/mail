package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.JmapType
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.mail.EmailBodyValue
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.received
import com.otusfoss.mail.core.messages.data.boxes
import com.otusfoss.mail.core.messages.data.isReaction
import com.otusfoss.mail.core.messages.data.reactionEmoji
import com.otusfoss.mail.core.messages.data.reactionTarget
import com.otusfoss.mail.core.messages.data.toSender
import com.otusfoss.mail.core.messages.domain.MessageReaction
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Instant

/**
 * A thread's emails split into the [shown] ones and the reactions folded into them. By the id of
 * the email they answer, [byEmail] gives the reactions to show, and [mailboxes] every folded
 * reaction email's mailboxes, so filing that email from the Read view takes its reactions along.
 * A reaction whose emoji, sender, or email is not known stays shown, so nothing it says is lost.
 */
internal class ThreadReactions(
    val shown: List<EmailObject>,
    val byEmail: Map<String, List<MessageReaction>>,
    val mailboxes: Map<String, Map<String, Set<String>>>,
)

/**
 * [this] with each reaction folded into the email it answers. A person's newest reaction to an
 * email replaces their earlier ones, and an empty one takes them back (RFC 9078, section 2). The
 * server lists a thread oldest first, so of two in the same second the later listed one wins.
 */
internal fun List<EmailObject>.foldReactions(accountId: String): ThreadReactions {
    val targets =
        filterNot { it.isReaction }
            .flatMap { email ->
                email.messageId
                    .orEmpty()
                    .filter { it.isNotBlank() }
                    .map { it to email.id }
            }.toMap()
    val folded = mapNotNull { it.folded(targets) }
    val byEmail =
        folded
            .groupBy { it.target to it.sender }
            .values
            .map { ofOnePerson -> ofOnePerson.sortedBy { it.sent }.last() }
            .groupBy { it.target }
            .mapValues { (_, reactions) -> reactions.toEmojiCounts(accountId) }
    val mailboxes =
        folded
            .groupBy { it.target }
            .mapValues { (_, reactions) -> reactions.associate { it.email.id to it.email.boxes } }
    val foldedIds = folded.map { it.email.id }.toSet()
    return ThreadReactions(filterNot { it.id in foldedIds }, byEmail, mailboxes)
}

/**
 * [emails] with the text values of their reactions' parts, a few bytes each, which the listed
 * properties leave out. Gmail's JSON part is no `textBody` part, so every text part's value comes.
 * When the server refuses, the reactions stay as they are and show as messages.
 */
internal suspend fun MailAccount.withReactionValues(emails: List<EmailObject>): List<EmailObject> {
    val ids = emails.filter { it.isReaction }.map { it.id }
    if (ids.isEmpty()) return emails
    val values = reactionValues(ids)
    return emails.map { email -> values[email.id]?.let { email.copy(bodyValues = it) } ?: email }
}

/** The text values of the emails [ids] by email id, in calls of at most `maxObjectsInGet`; none when refused. */
private suspend fun MailAccount.reactionValues(ids: List<String>): Map<String, Map<String, EmailBodyValue>> =
    try {
        ids
            .chunked(session.getBatch)
            .flatMap { chunk -> connection.request { call(valuesOf(chunk)) }.list }
            .associate { it.id to it.bodyValues }
    } catch (expected: JmapException) {
        emptyMap()
    }

private fun MailAccount.valuesOf(ids: List<String>) =
    GetMethod(EmailValuesType, id, JmapIds.Of(ids), VALUE_PROPERTIES, VALUE_ARGUMENTS)

private class FoldedReaction(
    val email: EmailObject,
    val target: String,
    val emoji: List<String>,
    val sender: EmailAddressKey,
) {
    val sent = email.received ?: Instant.DISTANT_PAST
}

/** This email as a reaction to one of [targets], by Message-ID; null when it cannot be shown as one. */
private fun EmailObject.folded(targets: Map<String, String>): FoldedReaction? {
    val sender = from?.firstOrNull()?.email?.takeIf { it.isNotBlank() }
    val target = reactionTarget?.takeIf { isReaction && sender != null }?.let(targets::get) ?: return null
    return reactionEmoji()?.let { FoldedReaction(this, target, it, EmailAddressKey(sender.orEmpty())) }
}

/** Each emoji of [this] once, with everyone who sent it, in the order they first appear. */
private fun List<FoldedReaction>.toEmojiCounts(accountId: String): List<MessageReaction> =
    sortedBy { it.sent }
        .flatMap { reaction ->
            reaction.emoji.map {
                it to
                    reaction.email.from
                        ?.firstOrNull()
                        .toSender(accountId)
            }
        }.groupBy({ it.first }, { it.second })
        .map { (emoji, people) -> MessageReaction(emoji, people.distinctBy { EmailAddressKey(it.address) }) }

/** Only an Email's id and text values, which [reactionValues] reads. */
@Serializable
private data class EmailValues(
    val id: String,
    val bodyValues: Map<String, EmailBodyValue> = emptyMap(),
)

private val EmailValuesType = JmapType("Email", JmapCapability.MAIL, EmailValues.serializer())

private val VALUE_PROPERTIES = listOf("id", "bodyValues")

/** A reaction holds a few emoji; anything longer is cut, and a cut value is never read. */
private val VALUE_ARGUMENTS =
    mapOf(
        "fetchAllBodyValues" to JsonPrimitive(true),
        "maxBodyValueBytes" to JsonPrimitive(MAX_REACTION_BYTES),
    )

private const val MAX_REACTION_BYTES = 256
