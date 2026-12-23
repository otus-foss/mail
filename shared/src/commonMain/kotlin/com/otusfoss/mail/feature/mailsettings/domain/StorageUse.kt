package com.otusfoss.mail.feature.mailsettings.domain

/** What one account takes on the device: [mailBytes] of cached mail and its pictures, and downloaded files. */
data class StorageUse(
    val mailBytes: Long,
    val attachmentBytes: Long,
)
