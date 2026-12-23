package com.otusfoss.mail.core.settings.domain

import com.otusfoss.mail.core.storage.LenientJson
import com.otusfoss.mail.core.storage.StoreField
import com.otusfoss.mail.core.storage.StoreSpec
import com.otusfoss.mail.core.storage.TextCodec
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Text saved to insert into mail: its [html] as the editor wrote it, and [text] without formatting. */
@Serializable
data class MailTemplate(
    val id: String,
    val name: String,
    val html: String,
    val text: String,
) {
    /** The start of the text on one line. */
    val preview: String
        get() =
            text
                .lineSequence()
                .map(String::trim)
                .filter(String::isNotEmpty)
                .joinToString(" ")
}

/** An id for a template that has none yet. */
@OptIn(ExperimentalUuidApi::class)
fun newTemplateId(): String = Uuid.random().toString()

/** The template that has [name], compared without case and outer spaces, other than the one with [exceptId]. */
fun List<MailTemplate>.named(
    name: String,
    exceptId: String? = null,
): MailTemplate? = firstOrNull { it.id != exceptId && it.name.trim().equals(name.trim(), ignoreCase = true) }

/** These templates with [template] in place of the one with its id, or else at the end. */
fun List<MailTemplate>.with(template: MailTemplate): List<MailTemplate> =
    if (any { it.id == template.id }) map { if (it.id == template.id) template else it } else this + template

/** These templates with [template] back at [index], or at the end when the list got shorter. */
fun List<MailTemplate>.restoring(
    template: MailTemplate,
    index: Int,
): List<MailTemplate> =
    if (any { it.id == template.id }) this else toMutableList().apply { add(index.coerceAtMost(size), template) }

/**
 * Where the templates of this device are kept, for every account, in the order they were saved,
 * under [TEMPLATES]. Templates that no longer read are set aside rather than lost.
 */
object TemplateStore : StoreSpec<String, String>("templates", TextCodec.Text, TextCodec.Text, commit = true) {
    val TEMPLATES = StoreField("templates", TextCodec.json(ListSerializer(MailTemplate.serializer()), LenientJson))
}
