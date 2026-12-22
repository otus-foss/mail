package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.mail.core.codes.domain.CodeMail
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.codes.domain.codeEndOf
import com.otusfoss.mail.core.codes.domain.codeOfferedUntil
import com.otusfoss.mail.core.codes.domain.findSignInCode
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.LIST_ID_PROPERTY
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.isDraft
import com.otusfoss.mail.core.mail.isSeen
import com.otusfoss.mail.core.mail.received
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.domain.displayAddress
import com.otusfoss.mail.core.messages.domain.displayLine
import com.otusfoss.mail.core.messages.domain.displayText
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.feature.notifications.domain.AlertFacts
import com.otusfoss.mail.feature.notifications.domain.AlertRules
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.feature.notifications.domain.cutTo
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * The alerted [ids] of [account]'s login whose mail would no longer alert: read, out of every
 * mailbox it alerts from, or gone. It asks nothing for no ids.
 */
internal suspend fun Mailboxes.handledAlerts(
    account: MailAccount,
    ids: List<String>,
    rules: AlertRules,
): List<AlertedMail> {
    if (ids.isEmpty()) return emptyList()
    lateinit var emails: JmapCall<GetResult<EmailObject>>
    val (folders, response) =
        send(account) { emails = call(GetMethod(EmailType, account.id, JmapIds.Of(ids), ALERTED_PROPERTIES)) }
    val inboxes = inboxIds(folders)
    val alertable = alertableIds(folders)
    val waiting =
        response[emails]
            .list
            .filter { it.waitsIn(alertable) && rules.level(it.alertFacts(account.login.id, inboxes)) != null }
            .map { it.id }
            .toSet()
    return ids
        .filterNot { it in waiting }
        .map { AlertedMail(account.login.id, it) }
}

internal fun inboxIds(folders: List<MailFolder>): Set<String> =
    folders
        .filter { it.role == MailboxRole.Inbox }
        .map { it.id }
        .toSet()

/**
 * The mailboxes whose unread mail may alert: every one whose role does not stay quiet. The phone
 * rules then decide; without a rule, only the inbox alerts.
 */
internal fun alertableIds(folders: List<MailFolder>): Set<String> =
    folders
        .filterNot { it.role?.staysQuiet == true }
        .map { it.id }
        .toSet()

/** What the phone rules read of this email. */
internal fun EmailObject.alertFacts(
    loginId: String,
    inboxes: Set<String>,
): AlertFacts =
    AlertFacts(
        loginId = loginId,
        mailboxIds = mailboxIds.filterValues { it }.keys,
        inInbox = mailboxIds.any { it.value && it.key in inboxes },
        from = from.orEmpty().map { it.email },
        to = to.orEmpty().map { it.email },
        cc = cc.orEmpty().map { it.email },
        subject = subject.orEmpty(),
        listId = listId,
        keywords = keywords.filterValues { it }.keys,
    )

private val ALERTED_PROPERTIES =
    listOf("id", "mailboxIds", "keywords", "receivedAt", "from", "to", "cc", "subject", LIST_ID_PROPERTY)

/** Unread, not a draft, and in one of [inboxes]: mail worth an alert. */
internal fun EmailObject.waitsIn(inboxes: Set<String>): Boolean =
    mailboxIds.any { it.value && it.key in inboxes } &&
        !isSeen &&
        !isDraft

/** The one-time code this email's subject and [texts] give. */
internal fun EmailObject.findCode(texts: List<String>): SignInCode? =
    findSignInCode(CodeMail(subject.orEmpty().cutForAlert(), texts, fromList = listId != null))

/**
 * This alert as it is first built. A sender's words are cut to what an alert can use, before
 * anything reads or marks them, so none of that takes long or outgrows what Android carries between
 * processes. Then comes the code those words give, none in the user's own draft, and while
 * [findDates] the end of that code, counted from when the mail [arrived]; [recorded] is the lifetime
 * the mail's saved record names.
 */
internal fun NewMail.readForAlert(
    fromList: Boolean,
    findDates: Boolean,
    arrived: Instant?,
    recorded: Duration? = null,
): NewMail {
    val alert =
        copy(
            sender = sender.cutForAlert(),
            subject = subject.cutForAlert(),
            preview = preview.cutForAlert(),
            // The delivered addresses name the user and stand last, so the cut keeps them.
            recipients = recipients.filter { it.length <= MAX_ADDRESS_LENGTH }.takeLast(MAX_RECIPIENTS),
        )
    val found = if (draft) null else findSignInCode(CodeMail(alert.subject, listOf(alert.preview), fromList))
    val end = found?.takeIf { findDates }?.let { codeEndOf(arrived, it) { recorded } }
    return alert.copy(code = found?.value, codeExpiresAt = end?.expiresAt)
}

/**
 * This alert with its code over, when the mail [arrived] so long ago that a list no longer offers a
 * code whose end nothing names. An end that is named stands. A code still on offer gets no end here,
 * which would take its alert away.
 */
internal fun NewMail.overAfterADay(
    arrived: Instant?,
    now: Instant,
): NewMail {
    val until = arrived?.takeIf { code != null && codeExpiresAt == null }?.let { codeOfferedUntil(it, end = null) }
    return if (until != null && until <= now) copy(codeExpiresAt = until) else this
}

private fun String.cutForAlert(): String = cutTo(MAX_ALERT_TEXT)

/** Far more than a notification shows. */
private const val MAX_ALERT_TEXT = 1_000

/** The longest address mail can be delivered to (RFC 5321, section 4.5.3.1.3). */
private const val MAX_ADDRESS_LENGTH = 254

/** Every button of an alert carries these addresses, so a mail to thousands would stop the alert. */
private const val MAX_RECIPIENTS = 500

/**
 * The alert for this email, its text cleaned as the inbox cleans it, so a sender cannot fake another.
 * While [findDates], a code whose preview says how long it works gets its end.
 */
internal fun EmailObject.toNewMail(
    account: MailAccount,
    findDates: Boolean,
): NewMail {
    val from = from?.firstOrNull()
    val arrived = received
    return NewMail(
        loginId = account.login.id,
        emailId = id,
        sender =
            shownName(
                from?.name.orEmpty().displayLine(),
                from?.email.orEmpty().displayAddress(),
            ),
        subject = subject.orEmpty().displayLine(),
        preview = preview.displayText(),
        // One malformed date must not stop every later check.
        receivedAt = arrived ?: Clock.System.now(),
        recipients = (to.orEmpty() + cc.orEmpty()).map { it.email } + deliveredAddresses,
    ).readForAlert(fromList = listId != null, findDates, arrived)
}
