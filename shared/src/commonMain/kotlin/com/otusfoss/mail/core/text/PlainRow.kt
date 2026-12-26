package com.otusfoss.mail.core.text

/** A line as [plainLines] reads it, and where each of its [cells] stands in it, empty ones included. */
internal class PlainRow(
    val text: String,
    val cells: List<IntRange> = listOf(text.indices),
)
