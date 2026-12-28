package com.otusfoss.mail.core.datemodel

import kotlin.io.encoding.Base64

/**
 * A model file of about a kilobyte with made-up weights: two layers and thirteen pieces. What it
 * says of a text means nothing, but it is what PyTorch says with the same weights.
 * `../ml/models/date-detection/tiny.py` writes it.
 */
internal val TINY_MODEL: ByteArray =
    Base64.decode(
        listOf(
            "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",
            "WXm8L6v+PZyUEb4dlOW+k2BIPg==",
        ).joinToString(""),
    )
