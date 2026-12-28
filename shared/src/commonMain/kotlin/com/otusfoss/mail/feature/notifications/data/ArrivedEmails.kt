package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.JmapResponse
import com.otusfoss.mail.core.mail.DELIVERY_PROPERTIES
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.LIST_ID_PROPERTY
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.ThreadType
import com.otusfoss.mail.core.mail.isMuted
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.feature.notifications.domain.AlertRules
import com.otusfoss.mail.feature.notifications.domain.NewMail
import kotlin.time.Instant

/**
 * The alerts for those of the new [ids] of [account]'s login that are unread, in an inbox or where
 * [rules] alert, and not in a muted conversation. It reads them in batches the server's
 * `maxObjectsInGet` allows.
 */
internal suspend fun Mailboxes.unreadInInbox(
    account: MailAccount,
    ids: List<String>,
    rules: AlertRules,
    findDates: Boolean,
    now: Instant,
): List<NewMail> = ids.chunked(account.session.getBatch).flatMap { alertsFor(account, it, rules, findDates, now) }

private suspend fun Mailboxes.alertsFor(
    account: MailAccount,
    ids: List<String>,
    rules: AlertRules,
    findDates: Boolean,
    now: Instant,
): List<NewMail> {
    lateinit var emails: JmapCall<GetResult<EmailObject>>
    lateinit var members: JmapCall<GetResult<EmailObject>>
    val (folders, response) =
        send(account) {
            emails = call(GetMethod(EmailType, account.id, JmapIds.Of(ids), EMAIL_PROPERTIES))
            val threads =
                call(GetMethod(ThreadType, account.id, JmapIds.Result(emails.resultOf("/list/*/threadId"))))
            members =
                call(
                    GetMethod(
                        EmailType,
                        account.id,
                        JmapIds.Result(threads.resultOf("/list/*/emailIds")),
                        MEMBER_PROPERTIES,
                    ),
                )
        }
    val muted = mutedThreads(response, members) ?: mutedThreads(response, emails).orEmpty()
    val inboxes = inboxIds(folders)
    val roles = folders.mapNotNull { it.role }.toSet()
    val canSend =
        JmapCapability.SUBMISSION in
            account.session.accounts[account.id]
                ?.capabilities
                .orEmpty()
    val alertable = alertableIds(folders)
    val alerted =
        response[emails]
            .list
            .filter { it.waitsIn(alertable) }
            .filterNot { it.threadId in muted }
            .mapNotNull { email ->
                rules.level(email.alertFacts(account.login.id, inboxes))?.let { level ->
                    email to
                        email.toNewMail(account, findDates).copy(mailboxRoles = roles, canSend = canSend, level = level)
                }
            }
    return if (findDates) AlertCodeLifetimes(account, now).added(alerted) else alerted.map { it.second }
}

/**
 * The threads with an email of [found] the user muted; null when the server refused the call.
 * A thread too long for one `Email/get` gets its members refused, so the new emails' own
 * keywords answer instead, and a refused thread mutes none, since a missed notification is
 * worse than an unwanted one.
 */
private fun mutedThreads(
    response: JmapResponse,
    found: JmapCall<GetResult<EmailObject>>,
): Set<String>? =
    try {
        response[found]
            .list
            .filter { it.isMuted }
            .map { it.threadId }
            .toSet()
    } catch (expected: JmapException) {
        null
    }

private val EMAIL_PROPERTIES =
    listOf(
        "id",
        "threadId",
        "mailboxIds",
        "keywords",
        "from",
        "to",
        "cc",
        "subject",
        "preview",
        "receivedAt",
        LIST_ID_PROPERTY,
    ) + DELIVERY_PROPERTIES

private val MEMBER_PROPERTIES = listOf("id", "threadId", "keywords", "receivedAt")
