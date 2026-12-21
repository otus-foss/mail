package com.otusfoss.mail.core.text

/** This text made safe inside HTML, as content or a quoted attribute: `&`, `<`, `>`, and `"` become references. */
fun String.escapeHtml(): String =
    replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
