package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.otusfoss.core.designsystem.shared.overlays.components.OptionsItem
import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.presentation.components.AddToCalendar
import com.otusfoss.mail.core.dates.presentation.components.MailDateSheet
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.FolderChange
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.core.messages.presentation.ReadLaterChange
import com.otusfoss.mail.core.messages.presentation.actions.OfferedAction
import com.otusfoss.mail.core.messages.presentation.components.MoveChoice
import com.otusfoss.mail.feature.read.domain.participants
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ReadPage
import com.otusfoss.mail.feature.read.presentation.ReadSheet
import com.otusfoss.mail.feature.read.presentation.ReadState
import com.otusfoss.mail.feature.read.presentation.readMenu

/**
 * What every part of an open message's screen works from: the [row] the list shows, its
 * [actions], its [read] context, the screen's [state], and the Move to
 * sheet. [perform] runs an action, closing the page first when it takes the row away.
 */
internal class ReadParts(
    val row: MailMessage,
    val actions: MessageActions?,
    val read: ReadContext,
    val state: ReadState,
    val moveChoice: MoveChoice,
    private val onClose: () -> Unit,
) {
    fun perform(action: OfferedAction) {
        if (action.leaves) onClose()
        action.run()
    }

    fun close() = onClose()

    /**
     * Files the conversation as [change] says. A change that takes the row off the list closes the
     * page first, as filing does; otherwise the pages show it at once and go back if it is refused.
     */
    fun refile(change: FolderChange) {
        if (!change.changes) return
        if (change.leavesList) onClose()
        read.services.edits?.refile(change)
    }

    /** The loaded body of [page]; null while it loads or after it failed. */
    fun content(page: MailMessage): MessageContent? = (state.bodies.body(page) as? PageBody.Loaded)?.content
}

/** The subject of the mail that holds [dated], which the row stands for until its pages load. */
private fun ReadParts.subjectOf(dated: DatedMail): String =
    state.pages.firstOrNull { it.emailId == dated.mail.emailId }?.subject ?: row.subject

/** The sheet for a person a message names, which the app supplies; it shows until it runs `onDismiss`. */
fun interface PersonSheet {
    @Composable
    fun Show(
        person: MailSender,
        onDismiss: () -> Unit,
    )
}

/** The New folder sheet for an account, which the app supplies; it shows until it runs `onDismiss`. */
fun interface NewFolderSheet {
    @Composable
    fun Show(
        accountId: String,
        onDismiss: () -> Unit,
    )
}

/** How the pages look, once the account's known people have loaded for the image rule. */
@Composable
internal fun rememberPageLook(
    read: ReadContext,
    state: ReadState,
    row: MailMessage,
): ReadPageLook {
    val account = row.location.accountId
    val toasts = read.effects.toasts
    // The images toast's Show acts on this screen's pages, so the toast leaves with the screen.
    DisposableEffect(toasts) { onDispose { toasts.dismiss(ImagesPrompt) } }
    val known by produceState<Set<EmailAddressKey>?>(null, account) {
        value = read.privacy.known.addresses(account)
    }
    return ReadPageLook(read, state, row, known, read.folders.of(row).associateBy { it.id })
}

/**
 * The ⋯ menu for [page], the page at [index], with what the bar of [actions] leaves out at the end.
 * Each action runs through [perform].
 */
@Composable
internal fun rememberReadMenu(
    parts: ReadParts,
    look: ReadPageLook,
    actions: ReadActions,
    page: MailMessage,
    index: Int,
    perform: (OfferedAction) -> Unit,
): List<OptionsItem> {
    val row = parts.row
    val suggested by produceState<String?>(null, row.id) {
        value =
            parts.actions
                ?.moves
                ?.suggested(row)
                ?.label
    }
    val state = parts.state
    val content = parts.content(page)
    val menu =
        readMenu(
            ReadPage(
                page,
                parts.read.replies.own,
                index,
                state.pages.size,
                newsletter = content?.unsubscribe != null,
                listName = content?.listName,
                imagesBlocked = look.rule.blocks(page, state.bodies.body(page)),
                muted = state.muted == true,
                suggestedPath = suggested?.let(::listOf),
                people = participants(state.pages, parts.read.replies.own),
                category =
                    parts.read.services.categories
                        ?.placement(row),
            ),
        )
    return ReadMenuActions(actions.subject, page, content, parts.read, state, perform)
        .items(menu, actions.bar?.more(menu.covers).orEmpty())
}

/** The sheets over the Read view: the conversation's folders and category, a new folder, headers, and people. */
@Composable
internal fun ReadSheets(
    parts: ReadParts,
    look: ReadPageLook,
) {
    val state = parts.state
    val read = parts.read
    val row = parts.row
    val dismiss = { state.sheet = null }
    when (val sheet = state.sheet ?: return) {
        ReadSheet.Folders -> {
            FoldersSheet(
                row,
                state.mailboxes(row),
                look.folders.values.toList(),
                onApply = { added, removed -> parts.refile(FolderChange(row, state.mailboxes(row), added, removed)) },
                onNewFolder = read.folders.newFolder?.let { { state.sheet = ReadSheet.NewFolder } },
                onDismiss = dismiss,
            )
        }

        // Closing it goes back to the folders, where the new one can be ticked.
        ReadSheet.NewFolder -> {
            read.folders.newFolder?.Show(row.location.accountId) { state.sheet = ReadSheet.Folders }
        }

        is ReadSheet.Details -> {
            MessageDetailsSheet(sheet.message, { read.services.headers?.headers(sheet.message) }, dismiss)
        }

        is ReadSheet.Person -> {
            read.services.person?.Show(sheet.person, dismiss)
        }

        is ReadSheet.People -> {
            PeopleSheet(sheet.people, onPick = { state.sheet = ReadSheet.Person(it) }, onDismiss = dismiss)
        }

        is ReadSheet.Category -> {
            read.services.categories?.let { CategorySheet(row, it, sheet.sender, dismiss) }
        }

        is ReadSheet.Date -> {
            val today = read.display.today()
            MailDateSheet(
                sheet.dated,
                parts.subjectOf(sheet.dated),
                read.services.events,
                today,
                read.effects.toasts,
                dismiss,
                addsInLine = sheet.fromCard && state.addsFromLine(read.services, sheet.dated, today),
            )
        }

        is ReadSheet.AddDate -> {
            val subject = parts.subjectOf(sheet.dated)
            AddToCalendar(
                sheet.dated,
                subject,
                read.services.events,
                read.display.today(),
                read.effects.toasts,
                dismiss,
            )
        }
    }
}

/**
 * What the Read view's header does: Back, the sender and date pills, which show or hide the
 * details with [onDetails] and mark them [senderOpen], [readLater] for the bookmark, which is null
 * while Read later is off, and the ⋯ [menu].
 */
internal class ReadHeaderActions(
    val onBack: () -> Unit,
    val senderOpen: Boolean,
    val onDetails: () -> Unit,
    val readLater: ReadLaterChange?,
    val menu: List<OptionsItem>,
)
