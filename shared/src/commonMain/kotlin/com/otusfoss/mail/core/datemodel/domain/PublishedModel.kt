package com.otusfoss.mail.core.datemodel.domain

/** A date model the project published: where its file is, and the size and SHA-256 the file must have. */
class PublishedModel(
    val version: Int,
    val url: String,
    val bytes: Int,
    val sha256: String,
)

/** The model this build runs. `../ml/models/date-detection` makes it; its README says how to publish another. */
internal val DATE_MODEL =
    PublishedModel(
        version = 1,
        url = "https://github.com/otus-foss/mail/releases/download/date-model-1/date-model-1.bin",
        bytes = 13_820_131,
        sha256 = "c7efefad4a19fadb1849a2f5d35f7aaeded66d1bd4f75eadd07e6cbce03c51da",
    )
