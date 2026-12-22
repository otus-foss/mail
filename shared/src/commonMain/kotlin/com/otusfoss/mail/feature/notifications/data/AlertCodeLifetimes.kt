package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.mail.core.codes.domain.codeKey
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.received
import com.otusfoss.mail.core.messages.data.htmlBeside
import com.otusfoss.mail.core.messages.data.textBodyValues
import com.otusfoss.mail.core.messages.data.toMessageHtml
import com.otusfoss.mail.core.messages.domain.displayText
import com.otusfoss.mail.feature.notifications.domain.NewMail
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Gives [account]'s alerts the end of a code whose lifetime the preview leaves out but the message's
 * text says.
 */
internal class AlertCodeLifetimes(
    private val account: MailAccount,
) {
    /**
     * The alerts of [alerted] mail. The text of the mail with a code and no end is read, once and in
     * one request; an alert whose text cannot be had within [TEXT_WAIT] goes without an end rather
     * than late.
     */
    suspend fun added(alerted: List<Pair<EmailObject, NewMail>>): List<NewMail> {
        val open = alerted.filter { (_, alert) -> alert.code != null && alert.codeExpiresAt == null }
        val bodies = if (open.isEmpty()) emptyMap() else bodies(open.map { (email, _) -> email.id })
        return alerted.map { (email, alert) ->
            val end = bodies[email.id]?.let { email.codeEndIn(it, alert.code.orEmpty()) }
            if (end == null) alert else alert.copy(codeExpiresAt = end)
        }
    }

    private suspend fun bodies(ids: List<String>): Map<String, EmailObject> =
        withTimeoutOrNull(TEXT_WAIT) {
            jmapCallOr(null) {
                account.connection.call(
                    GetMethod(EmailType, account.id, JmapIds.Of(ids), TEXT_PROPERTIES, TEXT_ARGUMENTS),
                )
            }
        }?.list.orEmpty().associateBy { it.id }

    /** When the code [value] ends, by the lifetime [body], this email's text, says of that same code. */
    private fun EmailObject.codeEndIn(
        body: EmailObject,
        value: String,
    ): Instant? {
        val text = body.textBodyValues().joinToString("\n") { it.value }.displayText()
        val found = findCode(listOfNotNull(text, body.htmlBeside(body.toMessageHtml()))) ?: return null
        val arrived = received ?: return null
        return found.takeIf { codeKey(it.value) == codeKey(value) }?.expiresAt(arrived)
    }

    private companion object {
        /** An alert is worth more now than with its end. */
        val TEXT_WAIT = 2.seconds

        /** A code and its lifetime stand near the top; this is room to spare. */
        const val MAX_TEXT_BYTES = 16 * 1024

        // `receivedAt` is a property an Email cannot be read without.
        val TEXT_PROPERTIES = listOf("id", "receivedAt", "textBody", "htmlBody", "bodyValues")
        val TEXT_ARGUMENTS =
            mapOf(
                "bodyProperties" to JsonArray(listOf("partId", "type").map(::JsonPrimitive)),
                "fetchTextBodyValues" to JsonPrimitive(true),
                "fetchHTMLBodyValues" to JsonPrimitive(true),
                "maxBodyValueBytes" to JsonPrimitive(MAX_TEXT_BYTES),
            )
    }
}
