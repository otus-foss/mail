package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.messages.domain.AttachmentBlob

/** The blob each file only the server held had before it moved, by its attachment's id. */
internal class FirstBlobs {
    private val blobs = mutableMapOf<String, AttachmentBlob>()

    fun of(
        id: String,
        accountId: String,
    ): AttachmentBlob? = blobs[id]?.takeIf { it.accountId == accountId }

    /** Remembers [blob] for [id], unless an earlier one is known. */
    fun keep(
        id: String,
        blob: AttachmentBlob,
    ) {
        blobs.getOrPut(id) { blob }
    }

    /** Forgets the blobs of [accountId], so a draft that returns there uploads its files again. */
    fun forget(accountId: String) {
        blobs.values.removeAll { it.accountId == accountId }
    }
}
