package com.otusfoss.mail.feature.sidebar.presentation

import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_folder
import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.SharedFolder
import com.otusfoss.mail.core.mailbox.combinedFolders
import com.otusfoss.mail.core.mailbox.sharedFolders
import com.otusfoss.mail.core.settings.domain.InboxContents
import com.otusfoss.mail.core.settings.domain.PinSize
import com.otusfoss.mail.core.settings.domain.SidebarLayout
import com.otusfoss.mail.core.settings.domain.SidebarPin
import com.otusfoss.mail.core.settings.presentation.symbol
import com.otusfoss.mail.core.settings.presentation.title
import org.jetbrains.compose.resources.DrawableResource

/**
 * A sidebar mailbox, the same for every account, holding each account's [folders] of its kind.
 * A pinned folder of the user's own is [shared], so its icon takes the folder's color. In the grid
 * it spans [size].
 */
internal data class SidebarMailbox(
    val title: String,
    val icon: DrawableResource,
    val pin: SidebarPin,
    val folders: List<MailFolder>,
    val shared: SharedFolder? = null,
    val size: PinSize = PinSize.Small,
)

/** A saved view as the sidebar lists it. App wiring names them, because views live in the inbox feature. */
internal data class SidebarView(
    val id: String,
    val name: String,
)

/**
 * Each pin of [layout] that some account or saved view has, in the user's order and at its size.
 * The Inbox counts the folders [inbox] lists: each account's inbox, and the other folders chosen
 * for it.
 */
internal fun sidebarMailboxes(
    accounts: List<AccountFolders>,
    inbox: InboxContents = InboxContents(),
    layout: SidebarLayout = SidebarLayout(),
    findDates: Boolean = true,
    views: List<SidebarView> = emptyList(),
): List<SidebarMailbox> {
    val pinnable = pinnableMailboxes(accounts, inbox, findDates, views).associateBy { it.pin }
    return layout.pinned.mapNotNull { pin -> pinnable[pin]?.copy(size = layout.sizeOf(pin)) }
}

/**
 * Every mailbox the accounts can pin, in the order Settings offers them: the Inbox, counting the
 * folders [inbox] lists, Read later while it is on, Conversations once an account has a Sent
 * folder, Reminders, Contacts, each system folder some account has, Scheduled even before one has it,
 * Upcoming while [findDates] is on, the user's saved [views], then their folders, parents before their
 * nested ones.
 */
internal fun pinnableMailboxes(
    accounts: List<AccountFolders>,
    inbox: InboxContents = InboxContents(),
    findDates: Boolean = true,
    views: List<SidebarView> = emptyList(),
): List<SidebarMailbox> =
    buildList {
        val inboxFolders =
            accounts.flatMap { account ->
                account.folders.filter { it.role in inbox.roles || (inbox.ownFolders && it.isCustom) }
            }
        add(pinned(SidebarPin.Inbox, inboxFolders))
        val readLater = accounts.mapNotNull { it.readLater }
        if (readLater.isNotEmpty()) add(pinned(SidebarPin.ReadLater, readLater))
        // Conversations has no folder of its own, so it shows no count.
        if (accounts.any { account -> account.folders.any { it.role == MailboxRole.Sent } }) {
            add(pinned(SidebarPin.Conversations, emptyList()))
        }
        add(pinned(SidebarPin.Reminders, emptyList()))
        // Subscriptions and Contacts are pages of their own, without a folder or a count.
        add(pinned(SidebarPin.Subscriptions, emptyList()))
        add(pinned(SidebarPin.Contacts, emptyList()))
        val combined = combinedFolders(accounts)
        // Scheduled shows before any account has the folder, which the first scheduled send makes.
        MailboxRole.combined
            .filter { it in combined || it == MailboxRole.Scheduled }
            .forEach { role -> add(pinned(SidebarPin.Role(role), combined[role].orEmpty())) }
        if (findDates) add(pinned(SidebarPin.Upcoming, emptyList()))
        // A view filters mail rather than holding it, so like Conversations it shows no count.
        views.forEach { view ->
            val pin = SidebarPin.View(view.id)
            add(SidebarMailbox(view.name, pin.symbol, pin, folders = emptyList()))
        }
        sharedFolders(accounts).flatMap { it.flatten() }.forEach { folder ->
            add(
                SidebarMailbox(
                    folder.name,
                    Res.drawable.symbol_folder,
                    SidebarPin.Folder(folder.key),
                    folder.folders,
                    folder,
                ),
            )
        }
    }

/** The mailbox of a pin that is not one of the user's folders, under the pin's own title and symbol. */
private fun pinned(
    pin: SidebarPin,
    folders: List<MailFolder>,
): SidebarMailbox = SidebarMailbox(checkNotNull(pin.title), pin.symbol, pin, folders)
