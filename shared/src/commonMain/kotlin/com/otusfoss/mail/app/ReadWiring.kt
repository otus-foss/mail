package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.otusfoss.mail.core.codes.presentation.CodeEnds
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.presentation.MailEdits
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.core.messages.presentation.actions.ScheduledActions
import com.otusfoss.mail.core.settings.domain.allowingSender
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.folders.presentation.FolderDialog
import com.otusfoss.mail.feature.folders.presentation.account
import com.otusfoss.mail.feature.folders.presentation.components.FolderActions
import com.otusfoss.mail.feature.folders.presentation.components.FolderDialogs
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.inbox.presentation.components.PreviewBody
import com.otusfoss.mail.feature.inbox.presentation.components.ReadView
import com.otusfoss.mail.feature.read.presentation.ReadCategories
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ReadDisplay
import com.otusfoss.mail.feature.read.presentation.ReadEdits
import com.otusfoss.mail.feature.read.presentation.ReadEffects
import com.otusfoss.mail.feature.read.presentation.ReadFiles
import com.otusfoss.mail.feature.read.presentation.ReadLoads
import com.otusfoss.mail.feature.read.presentation.ReadPrivacy
import com.otusfoss.mail.feature.read.presentation.ReadRelay
import com.otusfoss.mail.feature.read.presentation.ReadReplies
import com.otusfoss.mail.feature.read.presentation.ReadSender
import com.otusfoss.mail.feature.read.presentation.ReadSenderMail
import com.otusfoss.mail.feature.read.presentation.ReadServices
import com.otusfoss.mail.feature.read.presentation.components.MessagePreviewBody
import com.otusfoss.mail.feature.read.presentation.components.NewFolderSheet
import com.otusfoss.mail.feature.read.presentation.components.PersonSheet
import com.otusfoss.mail.feature.read.presentation.readFolders
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import kotlinx.coroutines.launch

/**
 * Connects the Read view to the app: the services behind its pages, strips, and menu, the saved
 * privacy setting, and the folders of each account. Its changes are [edits] on behalf of the list
 * it opened from. Its toasts and their work belong to the process, see [MailServices.work].
 * [folderActions] make the folders that the folders sheet starts. On the relay image route, pages
 * show images from [relay]'s cache and states. One per [MailStates].
 */
internal class ReadWiring(
    private val services: MailServices,
    private val behavior: MailBehaviorState,
    private val folders: FolderStates,
    private val edits: MailEdits,
    private val folderActions: FolderActions,
    private val codeEnds: CodeEnds,
    private val relay: ReadRelay = ReadRelay(),
) {
    private val effects =
        ReadEffects(
            edits.toasts.toasts,
            launch = { task -> services.work.launch { task() } },
            services.archivedNewsletters,
            services.stores.unsubscriptions,
        )
    private val privacy =
        ReadPrivacy(
            setting = { behavior.behavior.read.remoteImages },
            allowed = { behavior.behavior.read.allowedSenders },
            known = services.knownPeople,
            allowSender = { address -> behavior.updateRead { it.allowingSender(address) } },
            route = { behavior.behavior.read.imageRoute },
            relay = relay,
        )
    private val files =
        ReadFiles(
            services.attachments.watched(services.dates.foreground),
            services.pickers.savedFiles,
            services.pickers.printer,
            services.network,
        )

    private val categories =
        ReadCategories({ behavior.behavior.list.categories }) { address, category ->
            behavior.updateList { it.copy(categories = it.categories.withSender(address, category)) }
        }

    /**
     * The Read view of messages that [feed] lists, whose folder, when it shows one, is left out of
     * strips. Only a [sorted] list, the Inbox, offers its categories in the ⋯ menu.
     */
    fun context(
        feed: InboxFeedState,
        person: PersonSheet?,
        own: OwnAddresses,
        sorted: Boolean,
        scheduled: ScheduledActions,
        onCompose: (ComposeRequest) -> Unit,
    ): ReadContext =
        ReadContext(
            loads = loads(),
            folders =
                readFolders(
                    folders.all::account,
                    { feed.mailScope },
                    folders.colors::colorOf,
                    NewFolderSheet { accountId, onDismiss ->
                        val dialog = FolderDialog.Create(accountId, parentId = null)
                        FolderDialogs(dialog, folders.all.account(accountId), folderActions) {
                            if (it == null) onDismiss()
                        }
                    },
                ),
            privacy = privacy,
            services =
                ReadServices(
                    services.newsletters,
                    services.headers,
                    ReadEdits(edits, feed),
                    person,
                    files,
                    categories.takeIf { sorted },
                    ReadSender(
                        services.blocks,
                        ReadSenderMail(services.senderMails, services.requests::openMessage),
                    ),
                    services.deliveries,
                    services.invites,
                    services.dates.events,
                    services.reminders.kept,
                ),
            effects = effects,
            display =
                ReadDisplay(
                    showQuotes = { behavior.behavior.read.showQuotes },
                    zen = { behavior.behavior.read.zen },
                    setZen = { on -> behavior.updateRead { it.copy(zen = on) } },
                    today = { services.clock.today },
                    codeEnds = codeEnds,
                ),
            replies = ReadReplies(own, onCompose, scheduled),
        )

    /** What opening a mail loads, which nothing in the background may slow down. */
    private fun loads(): ReadLoads {
        val foreground = services.dates.foreground
        return ReadLoads(
            pages = { foreground.during { services.conversationMessages.load(it) } },
            content = { foreground.watched(services.bodies.content(it)) },
            links = services.links,
        )
    }
}

/**
 * What the Read view and the previews of [feed]'s rows on [page] work with, whose drafts close
 * back to that page, again when the feed changes. On a [sorted] page the ⋯ menu offers the
 * categories.
 */
@Composable
internal fun rememberReadContext(
    states: MailStates,
    feed: InboxFeedState,
    navigation: MailNavigation,
    page: MailPage,
    own: OwnAddresses,
    sorted: Boolean,
): ReadContext {
    val scheduled = rememberScheduledActions(states, navigation, page)
    return remember(states, feed, own, sorted) {
        states.reading.context(feed, contactSheet(states.contacts.cards, navigation), own, sorted, scheduled) {
            navigation.go(MailPage.Compose(it, parent = page))
        }
    }
}

/** The Read view a list's rows open in. */
internal fun ReadContext.view(actions: MessageActions): ReadView =
    ReadView { opened ->
        val cameFrom = if (opened.mixed) emptySet() else folders.cameFrom(opened.message)
        MessageScreen(opened.message, actions, opened.notice, this, cameFrom, opened.close)
    }

/** The body in the preview of a list's held row. */
internal fun ReadContext.previewBody(): PreviewBody =
    PreviewBody { message, onLoaded -> MessagePreviewBody(message, this, onLoaded) }
