package com.otusfoss.mail.core.codes.domain

/**
 * [text] between a left-to-right isolate and its end (Unicode UAX 9), so a right-to-left line does
 * not put its groups in the other order, as "482 913" would read "913 482".
 */
internal fun leftToRight(text: String): String = "$LEFT_TO_RIGHT_ISOLATE$text$POP_DIRECTIONAL_ISOLATE"

private const val LEFT_TO_RIGHT_ISOLATE = '\u2066'
private const val POP_DIRECTIONAL_ISOLATE = '\u2069'
