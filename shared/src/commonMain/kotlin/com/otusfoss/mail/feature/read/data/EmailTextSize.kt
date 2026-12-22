package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapType
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.messages.data.textFitsAhead
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/** All that a prefetch asks of an email before it fetches its body: the sizes of its parts. */
@Serializable
internal class EmailTextSize(
    val id: String,
    val textBody: List<EmailBodyPart> = emptyList(),
    val htmlBody: List<EmailBodyPart> = emptyList(),
) {
    /** Whether the text is small enough to come ahead. */
    val fitsAhead: Boolean get() = textFitsAhead(textBody, htmlBody)

    companion object {
        val Type = JmapType("Email", JmapCapability.MAIL, serializer())
        val PROPERTIES = listOf("id", "textBody", "htmlBody")
        val ARGUMENTS: Map<String, JsonElement> =
            mapOf("bodyProperties" to JsonArray(listOf("partId", "type", "size").map(::JsonPrimitive)))
    }
}
