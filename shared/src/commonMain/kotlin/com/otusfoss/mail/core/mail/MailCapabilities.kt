package com.otusfoss.mail.core.mail

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** The mail account capability's limits (RFC 8621, section 1.3.1). */
@Serializable
data class MailCapability(
    val mayCreateTopLevelMailbox: Boolean = true,
    val maxMailboxDepth: Long? = null,
    val maxSizeMailboxName: Long? = null,
    val maxMailboxesPerEmail: Long? = null,
)

/**
 * The submission account capability (RFC 8621, section 1.3.2): how many seconds ahead a send may
 * be held, and the SMTP extensions the server offers, by name.
 */
@Serializable
data class SubmissionCapability(
    val maxDelayedSend: Long = 0,
    val submissionExtensions: Map<String, JsonElement> = emptyMap(),
)
