package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapType
import com.otusfoss.mail.core.mail.EmailBodyPart
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/**
 * All that a prefetch asks of an email before it fetches its body: the sizes of its parts. Only
 * text costs anything, since a body comes without the bytes of images and files.
 */
@Serializable
internal class EmailTextSize(
    val id: String,
    val textBody: List<EmailBodyPart> = emptyList(),
    val htmlBody: List<EmailBodyPart> = emptyList(),
) {
    /** Whether the text is small enough to come ahead; mail without text has nothing to bring. */
    val fitsAhead: Boolean get() = textBytes in 1..PREFETCH_BYTES

    /** A part that serves as both the plain and the HTML body counts once. */
    private val textBytes: Long
        get() =
            (textBody + htmlBody)
                .filter { it.type.orEmpty().startsWith("text/", ignoreCase = true) }
                .distinctBy { it.partId }
                .sumOf { it.size }

    companion object {
        /** The most text a prefetch brings for one message; most mail holds far less. */
        const val PREFETCH_BYTES = 256_000L

        val Type = JmapType("Email", JmapCapability.MAIL, serializer())
        val PROPERTIES = listOf("id", "textBody", "htmlBody")
        val ARGUMENTS: Map<String, JsonElement> =
            mapOf("bodyProperties" to JsonArray(listOf("partId", "type", "size").map(::JsonPrimitive)))
    }
}
