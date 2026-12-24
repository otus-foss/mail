package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailBodyValue
import com.otusfoss.mail.core.mail.EmailObject

/** A cached mail with a plain part, an HTML part, or both, as the server splits them into bodies. */
internal fun dateMail(
    plain: String? = null,
    html: String? = null,
    subject: String = "Your booking",
    receivedAt: String = "2027-01-04T12:00:00Z",
    attachments: List<EmailBodyPart>? = null,
): EmailObject {
    val plainPart = plain?.let { EmailBodyPart("plain", type = "text/plain") }
    val htmlPart = html?.let { EmailBodyPart("html", type = "text/html") }
    return EmailObject(
        id = "m1",
        receivedAt = receivedAt,
        subject = subject,
        attachments = attachments,
        textBody = listOfNotNull(plainPart ?: htmlPart),
        htmlBody = listOfNotNull(htmlPart ?: plainPart),
        bodyValues =
            listOfNotNull(
                plain?.let { "plain" to EmailBodyValue(it) },
                html?.let { "html" to EmailBodyValue(it) },
            ).toMap(),
    )
}
