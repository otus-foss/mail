package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.JmapType
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailBodyValue
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.messages.data.isHtml
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/**
 * The HTML of each of [ids], up to [MAX_HTML_BYTES] a part, as the Read view joins it, a few
 * messages a request. A request the server cannot answer, such as for a body too large or that does
 * not read, is asked again one message at a time, and a message that still fails has none, so one
 * message never holds up the login's mail. Null when every message failed, which points at the
 * server or the request rather than the mail, so the caller keeps its state. A connection,
 * sign-in, or method failure throws.
 */
internal suspend fun MailAccount.prefetchHtml(ids: List<String>): Map<String, String>? {
    val read =
        ids
            .chunked(minOf(session.getBatch, BODY_BATCH))
            .flatMap { batch ->
                (bodiesOrNull(batch) ?: batch.associateWith { bodiesOrNull(listOf(it))?.get(it) }).toList()
            }.toMap()
    return if (ids.isNotEmpty() &&
        read.values.all { it == null }
    ) {
        null
    } else {
        read.mapValues { (_, html) -> html.orEmpty() }
    }
}

/**
 * The HTML of [ids] in one request, empty for an email the server no longer has; null when the
 * answer was too large or did not read.
 */
private suspend fun MailAccount.bodiesOrNull(ids: List<String>): Map<String, String?>? =
    try {
        val found =
            connection
                .call(GetMethod(EmailHtmlType, id, JmapIds.Of(ids), BODY_PROPERTIES, BODY_ARGUMENTS))
                .list
                .associate { it.id to it.html() }
        ids.associateWith { found[it].orEmpty() }
    } catch (expected: JmapException.ResponseTooLarge) {
        null
    } catch (expected: JmapException.NotJmap) {
        null
    }

/** Only the HTML of an Email, so the answer reads with exactly the properties it asked for. */
@Serializable
private class EmailHtml(
    val id: String,
    val htmlBody: List<EmailBodyPart>? = null,
    val bodyValues: Map<String, EmailBodyValue> = emptyMap(),
) {
    /** The HTML parts' text joined, as the Read view shows it. */
    fun html(): String =
        htmlBody
            .orEmpty()
            .filter { it.isHtml }
            .mapNotNull { part -> part.partId?.let { bodyValues[it]?.value } }
            .joinToString("\n")
}

private val EmailHtmlType = JmapType("Email", JmapCapability.MAIL, EmailHtml.serializer())

/**
 * The longest HTML part a discovery reads, the same as the Read view's, which shows no more. The
 * image tags before a cut still count.
 */
internal const val MAX_HTML_BYTES = 1_000_000

/** How many bodies one request reads at most, so an answer stays far below the client's limit. */
private const val BODY_BATCH = 4

private val BODY_PROPERTIES = listOf("id", "htmlBody", "bodyValues")
private val BODY_ARGUMENTS =
    mapOf(
        "bodyProperties" to JsonArray(listOf("partId", "type").map(::JsonPrimitive)),
        "fetchHTMLBodyValues" to JsonPrimitive(true),
        "maxBodyValueBytes" to JsonPrimitive(MAX_HTML_BYTES),
    )
