package com.otusfoss.mail.core.settings.data

import com.otusfoss.mail.core.settings.domain.HighlightAmount
import com.otusfoss.mail.core.settings.domain.HighlightLength
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal fun BehaviorSection.importKeys(saved: JsonObject): Set<String> {
    if (this != BehaviorSection.Reading) return keys
    // JsonValues accepts lists of lines. A highlight choice must be a single known string.
    return keys.filterTo(mutableSetOf()) { key ->
        when (key) {
            PHRASE_HIGHLIGHTS -> decodeHighlightLength(saved.scalarString(key)) != null
            HIGHLIGHT_AMOUNT -> decodeHighlightAmount(saved.scalarString(key)) != null
            else -> true
        }
    }
}

private fun JsonObject.scalarString(key: String): String? =
    (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun decodeHighlightLength(value: String?): HighlightLength? =
    HighlightLength.entries.firstOrNull { it.storageValue == value }

internal fun decodeHighlightAmount(value: String?): HighlightAmount? =
    HighlightAmount.entries.firstOrNull { it.storageValue == value }
