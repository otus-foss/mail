package com.otusfoss.mail.core.mail

import com.otusfoss.core.jmap.filterCondition
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** The mail whose [name] header contains [text] (RFC 8621, section 4.4.1). */
internal fun headerFilter(
    name: String,
    text: String,
) = filterCondition("header", JsonArray(listOf(JsonPrimitive(name), JsonPrimitive(text))))
