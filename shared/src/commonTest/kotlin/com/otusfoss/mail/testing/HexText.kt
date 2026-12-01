package com.otusfoss.mail.testing

/** The bytes [text] spells in hex, ignoring whitespace, so long values can wrap. */
fun hex(text: String): ByteArray = text.filterNot(Char::isWhitespace).hexToByteArray()
