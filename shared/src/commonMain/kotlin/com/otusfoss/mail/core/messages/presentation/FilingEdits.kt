package com.otusfoss.mail.core.messages.presentation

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
    emailIds: Set<String> = message.memberMailboxes.keys,
    filed: ((MailMessage) -> MailMessage)? = null,
): MailEdit =
    MailEdit(
        message,
        emailIds,
        leaves = feed.mailScope,
        row = filed,
        undo = filed?.let { takingBack(message, it(message)) } ?: { it },
        discards = discards,
    )

/**
 * Takes back what filing the row [before] as [filed] did to a row, and nothing changed since: a Read
 * later chosen while the server still answers a move it then refuses stays chosen.
 */
private fun takingBack(
    before: MailMessage,
    filed: MailMessage,
): (MailMessage) -> MailMessage {
    val was = before.memberMailboxes
    val made = filed.memberMailboxes
    return { row ->
        val mails =
            row.memberMailboxes.mapValues { (id, boxes) -> boxes.takingBack(was[id].orEmpty(), made[id].orEmpty()) }
        // After a later move, that one says where the row shows from.
        val shown = if (row.location.mailboxId == filed.location.mailboxId) before.location else row.location
        val folders = row.location.mailboxIds.takingBack(before.location.mailboxIds, filed.location.mailboxIds)
        row.withMailboxes(mails).copy(location = shown.copy(mailboxIds = folders))
    }
}

/** These folders with the step from [was] to [made] taken back. */
private fun Set<String>.takingBack(
    was: Set<String>,
    made: Set<String>,
): Set<String> = this - (made - was) + (was - made)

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
    edit: MailEdit = moveEdit(feed, message, target, leaving),
): Job =
    save(edit, feed, "Couldn't move the message to ${target.label}. Try again.") {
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
    val filed = withMailboxes(moved)
    val name = target.shortcut?.title ?: target.name
    val shown = filed.location.copy(mailboxId = target.folderId, mailbox = name, mailboxRole = target.shortcut)
    return filed.copy(location = shown)
}

/** [move] with the Undo toast, whose Undo waits for the move so the two cannot cross. */
internal fun MailEdits.moveWithUndo(
    feed: EditedList,
    message: MailMessage,
    target: MoveTarget,
    leaving: Set<String>,
) {
    // Made now: the list may show another scope by the time Undo is tapped.
    val edit = moveEdit(feed, message, target, leaving)
    val move = move(feed, message, target, leaving, edit)
    toasts.moved(target) { moveBack(feed, message, target, leaving, edit, after = move) }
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
    edit: MailEdit = moveEdit(feed, message, target, returning),
    after: Job? = null,
) {
    after?.join()
    val done = writer.moveBack(message, target.folderId, returning)
    if (done) {
        revert(edit)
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
