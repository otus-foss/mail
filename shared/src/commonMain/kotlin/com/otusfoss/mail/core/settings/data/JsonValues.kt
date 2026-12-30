package com.otusfoss.mail.core.settings.data

import com.otusfoss.core.storage.KeyValueEditor
import com.otusfoss.core.storage.KeyValueStore
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Settings held as JSON [values], so a settings file keeps them in the form the store does. Text
 * of several lines, such as the inbox pills, is a list with one item per line.
 */
internal class JsonValues(
    values: Map<String, JsonElement> = emptyMap(),
) : KeyValueStore {
    var values: Map<String, JsonElement> = values
        private set

    override fun string(key: String): String? = values[key]?.text

    override fun flag(key: String): Boolean? = values[key]?.flag

    override fun int(key: String): Int? = values[key]?.int

    override fun edit(changes: KeyValueEditor.() -> Unit) {
        values = values + buildMap { Editor(this).changes() }
    }

    /** These values with those of [saved] under [keys] in their place, except ones of another type. */
    fun with(
        saved: Map<String, JsonElement>,
        keys: Set<String>,
    ): JsonValues = JsonValues(values + saved.filter { (key, value) -> key in keys && value.fits(values[key]) })

    private class Editor(
        private val changes: MutableMap<String, JsonElement>,
    ) : KeyValueEditor {
        override fun put(
            key: String,
            value: String,
        ) {
            changes[key] =
                if ('\n' in value) JsonArray(value.split('\n').map(::JsonPrimitive)) else JsonPrimitive(value)
        }

        override fun put(
            key: String,
            value: Boolean,
        ) {
            changes[key] = JsonPrimitive(value)
        }

        override fun put(
            key: String,
            value: Int,
        ) {
            changes[key] = JsonPrimitive(value)
        }
    }
}

private val JsonElement.text: String?
    get() =
        when (this) {
            is JsonPrimitive -> contentOrNull.takeIf { isString }
            is JsonArray -> map { it.line ?: return null }.joinToString("\n")
            else -> null
        }

private val JsonElement.line: String?
    get() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

private val JsonElement.flag: Boolean?
    get() = (this as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull

private val JsonElement.int: Int?
    get() = (this as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull

/** Whether this is a value of the type [current] has. */
private fun JsonElement.fits(current: JsonElement?): Boolean =
    current != null &&
        (
            (text != null && current.text != null) || (flag != null && current.flag != null) ||
                (int != null && current.int != null)
        )
