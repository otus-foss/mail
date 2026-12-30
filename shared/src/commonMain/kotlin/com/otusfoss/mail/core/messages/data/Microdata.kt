package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.text.VOID
import com.otusfoss.mail.core.text.htmlAttributes
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The microdata of [html], fed one tag at a time. It keeps the elements open inside an item, and
 * gives each item that is no property of another to [onItem] once its element ends. An end tag
 * closes the nearest element of its name with whatever was left open inside it.
 */
internal class Microdata(
    private val html: String,
    private val onItem: (JsonObject) -> Unit,
) {
    private val open = mutableListOf<Element>()

    /** Set once an item nests past [MAX_TAG_DEPTH]: what was left out could change what was read. */
    private var tooDeep = false

    /** The element [name] whose tag starts at [start] and whose content starts at [contentStart]. */
    fun open(
        name: String,
        attributes: String,
        start: Int,
        contentStart: Int,
    ) {
        // Outside an item only the start of one matters, which saves reading the attributes of most tags.
        if (tooDeep || (open.isEmpty() && ITEM_STARTS.none { attributes.contains(it, ignoreCase = true) })) return
        // HTML ends a paragraph or a list item where the next one starts, without an end tag.
        if (name in IMPLIED_END && open.lastOrNull()?.name == name) closeLast(start)
        add(name, attributes, contentStart)
        if (open.size > MAX_TAG_DEPTH) {
            open.clear()
            tooDeep = true
        }
    }

    fun close(
        name: String,
        at: Int,
    ) {
        val index = open.indexOfLast { it.name == name }
        if (index < 0) return
        while (open.size > index) closeLast(at)
    }

    fun closeAll() {
        while (open.isNotEmpty()) closeLast(html.length)
    }

    private fun add(
        name: String,
        attributes: String,
        contentStart: Int,
    ) {
        val values = htmlAttributes(attributes).toMap()
        val properties = values["itemprop"]?.decodeReferences().tokens().map(::plainName)
        val item = itemOf(values)
        if (item == null && open.isEmpty()) return
        val written = VALUE_ATTRIBUTES.firstNotNullOfOrNull(values::get)?.decodeReferences()?.trim()
        if (item == null && written != null) addProperty(properties, JsonPrimitive(written))
        val empty = name in VOID || attributes.endsWith('/')
        if (empty) {
            if (item != null) finish(item, properties)
            return
        }
        val pending = if (item == null && written != null) emptyList() else properties
        open.add(Element(name, item, pending, contentStart))
    }

    private fun closeLast(at: Int) {
        val element = open.removeAt(open.lastIndex)
        when {
            element.item != null -> finish(element.item, element.properties)
            element.properties.isNotEmpty() -> addProperty(element.properties, textValue(element.contentStart, at))
        }
    }

    /** The visible text of a property's element, from a bounded part of it. */
    private fun textValue(
        from: Int,
        to: Int,
    ) = JsonPrimitive(html.substring(from, minOf(to, from + TEXT_VALUE_LIMIT)).htmlToText())

    private fun finish(
        item: SchemaItem,
        properties: List<String>,
    ) {
        val inside = open.any { it.item != null }
        when {
            inside && properties.isNotEmpty() -> addProperty(properties, item.build())
            item.typed -> onItem(item.build())
        }
    }

    private fun addProperty(
        properties: List<String>,
        value: JsonElement,
    ) {
        val item = open.lastOrNull { it.item != null }?.item ?: return
        properties.forEach { item.add(it, value) }
    }

    private class Element(
        val name: String,
        /** The item this element starts. */
        val item: SchemaItem?,
        /** The properties of the item around it that this element still has to fill. */
        val properties: List<String>,
        val contentStart: Int,
    )
}

/** An item being read. */
private class SchemaItem(
    private val types: List<String>,
) {
    private val properties = linkedMapOf<String, MutableList<JsonElement>>()

    val typed: Boolean get() = types.isNotEmpty()

    fun add(
        name: String,
        value: JsonElement,
    ) {
        if (!name.startsWith('@')) properties.getOrPut(name) { mutableListOf() }.add(value)
    }

    fun build(): JsonObject {
        val type = types.map(::JsonPrimitive).let { if (it.size == 1) it.single() else JsonArray(it) }
        val values = properties.mapValues { (_, values) -> values.singleOrNull() ?: JsonArray(values) }
        return JsonObject(if (typed) mapOf("@type" to type) + values else values)
    }
}

/** The item an element with these [attributes] starts, if any. */
private fun itemOf(attributes: Map<String, String>): SchemaItem? {
    if (ITEM_STARTS.none { it in attributes }) return null
    return SchemaItem(attributes["itemtype"]?.decodeReferences().tokens().map(::plainName))
}

private fun String?.tokens(): List<String> = orEmpty().split(SPACE).filter(String::isNotEmpty)

internal const val MAX_TAG_DEPTH = 64

/** Enough for any name or number with its markup, and it keeps each value's cost bounded. */
private const val TEXT_VALUE_LIMIT = 4_000
private val SPACE = Regex("""\s+""")
private val ITEM_STARTS = listOf("itemscope", "itemtype")

/** Where an element's value is written, when it is not the element's text. */
private val VALUE_ATTRIBUTES = listOf("content", "datetime", "href", "src")
private val IMPLIED_END = setOf("p", "li", "tr", "td", "th", "dt", "dd")
