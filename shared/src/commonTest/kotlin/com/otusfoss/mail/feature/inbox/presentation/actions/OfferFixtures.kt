package com.otusfoss.mail.feature.inbox.presentation.actions

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageFlag
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.presentation.FolderCleanup
import com.otusfoss.mail.core.messages.presentation.LabelChange
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.core.messages.presentation.MessageMarks
import com.otusfoss.mail.core.messages.presentation.MessageMoves
import com.otusfoss.mail.core.messages.presentation.MessageReminders
import com.otusfoss.mail.core.messages.presentation.MoveTarget
import com.otusfoss.mail.core.messages.presentation.actions.offer
import com.otusfoss.mail.core.settings.domain.ActionBehavior

/**
 * Message actions with no suggestions, rules, or Read later, for testing what is offered. They have
 * [reminders] and [cleanup] when given.
 */
internal fun offerActions(
    targets: (MailMessage) -> List<MoveTarget> = { emptyList() },
    onMove: (MailMessage, MoveTarget) -> Unit = { _, _ -> },
    canMark: (MailMessage, MessageFlag) -> Boolean = { _, _ -> true },
    onMark: (List<MailMessage>, MessageFlag, Boolean) -> Unit = { _, _, _ -> },
    label: (MailMessage, MoveTarget) -> LabelChange? = { _, _ -> null },
    reminders: MessageReminders? = null,
    putAway: (MailMessage) -> (() -> Unit)? = { null },
    cleanup: FolderCleanup? = null,
) = MessageActions(
    moves =
        MessageMoves(
            targets = targets,
            onMove = onMove,
            suggested = { null },
            futureSorting = { null },
            label = label,
        ),
    marks = MessageMarks(can = canMark, set = onMark),
    ruleForSender = { null },
    readLater = { null },
    saved = { ActionBehavior() },
    markReadOnOpen = { true },
    cleanup = cleanup,
    reminders = reminders,
    putAway = putAway,
)

/** A message from Ada in [accountId]'s Inbox, whose email id is "m" and [id]. */
internal fun offerMessage(
    id: String,
    accountId: String = "ada",
    unread: Boolean = false,
) = MailMessage(
    id,
    MailSender("Ada", "ada@example.org"),
    "Subject",
    "Body",
    ReceivedAt("2026-10-01", "12:00"),
    MailLocation("Inbox", accountId, accountId, mailboxId = "inbox", mailboxRole = MailboxRole.Inbox),
    MailAttributes(unread = unread),
    emailId = "m$id",
)
