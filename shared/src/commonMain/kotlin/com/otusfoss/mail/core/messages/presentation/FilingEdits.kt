package com.otusfoss.mail.core.messages.presentation

import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.inFolder
import com.otusfoss.mail.core.messages.domain.memberMailboxes
import com.otusfoss.mail.core.messages.domain.withMailboxes
import com.otusfoss.mail.core.settings.presentation.label
import kotlinx.coroutines.Job

/**
 * [message] off the list [feed] shows, until the server refuses the change; [discards] as in
 * [MailEdit]. A list that keeps filed mail shows the row as [filed] gives it instead.
 */
internal fun leaveEdit(
    feed: EditedList,
    message: MailMessage,
    discards: Boolean = false,
    filed: ((MailMessage) -> MailMessage)? = null,
): MailEdit =
    MailEdit(
        message,
        message.memberMailboxes.keys,
        leaves = feed.mailScope,
        row = filed,
        undo = { it.shownFrom(message.memberMailboxes, message.location) },
        discards = discards,
    )

/**
 * Moves [message] out of [leaving] into [target]: it leaves [feed] at once and comes back if the
 * server refuses. A successful move does not reload the list; [feed] keeps the message out of
 * loads that may predate the move. The returned job ends when the server has answered.
 */
internal fun MailEdits.move(
    feed: EditedList,
    message: MailMessage,
    target: MoveTarget,
    leaving: Set<String>,
): Job =
    save(moveEdit(feed, message, target, leaving), feed, "Couldn't move the message to ${target.label}. Try again.") {
        writer.move(message, target.folderId, leaving)
    }

private fun moveEdit(
    feed: EditedList,
    message: MailMessage,
    target: MoveTarget,
    leaving: Set<String>,
): MailEdit = leaveEdit(feed, message, discards = target.shortcut?.isBin == true) { it.movedTo(target, leaving) }

/** This row once a move took its emails out of [leaving] into [target], shown from there. */
private fun MailMessage.movedTo(
    target: MoveTarget,
    leaving: Set<String>,
): MailMessage {
    val left = leaving - target.folderId - ""
    val moved =
        memberMailboxes.mapValues { (_, boxes) ->
            if (boxes.any(left::contains)) boxes - left + target.folderId else boxes
        }
    val name = target.shortcut?.title ?: target.name
    return shownFrom(moved, location.copy(mailboxId = target.folderId, mailbox = name, mailboxRole = target.shortcut))
}

/** This row with its emails in [mailboxes], shown from the folder [shown] names. */
private fun MailMessage.shownFrom(
    mailboxes: Map<String, Set<String>>,
    shown: MailLocation,
): MailMessage {
    val filed = withMailboxes(mailboxes)
    val from =
        filed.location.copy(mailboxId = shown.mailboxId, mailbox = shown.mailbox, mailboxRole = shown.mailboxRole)
    return filed.copy(location = from)
}

/** [move] with the Undo toast, whose Undo waits for the move so the two cannot cross. */
internal fun MailEdits.moveWithUndo(
    feed: EditedList,
    message: MailMessage,
    target: MoveTarget,
    leaving: Set<String>,
) {
    val move = move(feed, message, target, leaving)
    toasts.moved(target) { moveBack(feed, message, target, leaving, after = move) }
}

/**
 * Puts [message] back in [returning], the folders a move to [target] took it out of, such as the
 * inbox after an archive or all its folders after a trash, then reloads [feed] so it shows again.
 * It waits for [after], the move itself. A toast's Undo runs it in work that outlives the
 * activity, so the outcome also reloads the screen on show.
 */
internal suspend fun MailEdits.moveBack(
    feed: EditedList,
    message: MailMessage,
    target: MoveTarget,
    returning: Set<String>,
    after: Job? = null,
) {
    after?.join()
    val done = writer.moveBack(message, target.folderId, returning)
    if (done) {
        revert(moveEdit(feed, message, target, returning))
        feed.refresh()
    }
    undone(done)
}

/**
 * Adds [message] to the folder [folderId], named [folderName], or takes it out, as Read later does.
 * When the change [leaves] the list [feed] shows, the message goes from it at once.
 */
internal fun MailEdits.setInFolder(
    feed: EditedList,
    message: MailMessage,
    folderId: String,
    folderName: String,
    saved: Boolean,
    leaves: Boolean,
) {
    val edit =
        if (leaves) {
            leaveEdit(feed, message) { it.inFolder(folderId, saved) }
        } else {
            MailEdit(
                message,
                message.memberMailboxes.keys,
                row = { it.inFolder(folderId, saved) },
                undo = { it.inFolder(folderId, !saved) },
            )
        }
    save(edit, feed, "Couldn't change $folderName. Try again.") { writer.setInFolder(message, folderId, saved) }
}
