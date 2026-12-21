package com.otusfoss.mail.feature.compose.domain

import kotlin.test.assertEquals

/** Checks that each of [promises] says a file comes with the mail, and that none of [others] does. */
internal fun assertAttachmentWording(
    promises: List<String>,
    others: List<String>,
) {
    assertEquals(emptyList(), promises.filter { it.attachmentMention() == null }, "Should ask")
    val asked = others.mapNotNull { text -> text.attachmentMention()?.let { "$text -> $it" } }
    assertEquals(emptyList(), asked, "Should not ask")
}
