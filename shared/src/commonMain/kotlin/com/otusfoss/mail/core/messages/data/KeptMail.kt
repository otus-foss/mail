package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.JmapResponse
import com.otusfoss.core.jmap.JmapType
import com.otusfoss.mail.core.mail.EmailObject
import kotlinx.serialization.Serializable

/**
 * Cached emails that changed on the server, by id: list [rows] and thread [members]. An email's
 * keywords and mailboxes are all that can change (RFC 8621, section 4), so the rest stays as it is.
 * With [checked], their dates are compared too: a server that lost its state may have been set up
 * again and give old ids to other emails.
 */
internal class KeptMail(
    val rows: Map<String, EmailObject> = emptyMap(),
    val members: Map<String, EmailObject> = emptyMap(),
    val checked: Boolean = false,
) {
    val ids: Set<String> = rows.keys + members.keys

    fun holds(marks: EmailMarks): Boolean =
        !checked || listOfNotNull(rows[marks.id], members[marks.id]).all { it.receivedAt == marks.receivedAt }
}

/** What can change of an Email, also its thread on some servers, and the date when it is asked for. */
@Serializable
internal class EmailMarks(
    val id: String,
    val keywords: Map<String, Boolean> = emptyMap(),
    val mailboxIds: Map<String, Boolean> = emptyMap(),
    val threadId: String = "",
    val receivedAt: String? = null,
)

private val EmailMarksType = JmapType("Email", JmapCapability.MAIL, EmailMarks.serializer())

private val MARK_PROPERTIES = listOf("id", "keywords", "mailboxIds", "threadId")

/**
 * Reads the marks of [ids] and gives their copies in [kept] with them. Emails the server no longer
 * has stay out, and [FetchedMail.otherMail] says when an id stands for another email than before.
 */
internal fun markGroup(
    accountId: String,
    ids: List<String>,
    kept: KeptMail,
): CallGroup<FetchedMail> =
    CallGroup(size = 1) {
        val properties = if (kept.checked) MARK_PROPERTIES + "receivedAt" else MARK_PROPERTIES
        val found = call(GetMethod(EmailMarksType, accountId, JmapIds.Of(ids), properties))
        return@CallGroup { response: JmapResponse ->
            val marks = response[found].list
            FetchedMail(
                rows = marks.mapNotNull { kept.rows[it.id]?.marked(it) },
                members = marks.mapNotNull { kept.members[it.id]?.marked(it) },
                otherMail = !marks.all(kept::holds),
            )
        }
    }

private fun EmailObject.marked(marks: EmailMarks) =
    copy(keywords = marks.keywords, mailboxIds = marks.mailboxIds, threadId = marks.threadId)
