package com.otusfoss.mail.core.mail

/** The value of an `Auto-Submitted` [header] in lower case, or null for none or `no` (RFC 3834, section 5). */
internal fun autoSubmittedValue(header: String?): String? =
    header
        ?.substringBefore(';')
        ?.trim()
        ?.lowercase()
        ?.takeIf { it.isNotEmpty() && it != "no" }

/**
 * Whether software sent this email without a person writing it: an automatic reply (RFC 3834), a
 * delivery or read report (`multipart/report`, RFC 6522), or a notice with an empty return path
 * (RFC 5321, section 4.5.5), which some servers send in place of a report.
 */
internal val EmailObject.isAutomatic: Boolean
    get() =
        autoSubmittedValue(autoSubmitted) != null ||
            contentType?.trim()?.startsWith("multipart/report", ignoreCase = true) == true ||
            returnPath?.trim() == "<>"
