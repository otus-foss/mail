package com.otusfoss.mail.testing

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** The Inbox and Receipts mailboxes, as a `Mailbox/get` list holds them. */
internal const val INBOX_AND_RECEIPTS =
    """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "r", "name": "Receipts"}"""

/** An unread email in mailbox [box], alone in its thread, received on 2026-10-18 at [hour]:00 UTC. */
internal fun emailAt(
    id: String,
    hour: Int,
    box: String = "a",
) = """{"id": "$id", "threadId": "t-$id", "subject": "Hi", "mailboxIds": {"$box": true}, "keywords": {},
            "receivedAt": "2026-10-18T${hour.toString().padStart(2, '0')}:00:00Z"}"""

/** Whether the email this server stores as [id] is marked read. */
internal fun FakeMailServer.seen(id: String): Boolean =
    requireNotNull(email(id)).getValue("keywords").jsonObject["\$seen"] == JsonPrimitive(true)
