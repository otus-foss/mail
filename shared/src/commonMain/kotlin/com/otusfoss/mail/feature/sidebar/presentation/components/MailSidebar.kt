package com.otusfoss.mail.feature.sidebar.presentation.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.sidebar.components.Sidebar
import com.otusfoss.core.designsystem.shared.sidebar.components.SidebarHeader
import com.otusfoss.core.designsystem.shared.sidebar.components.SidebarState
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing
import com.otusfoss.mail.core.mailbox.SharedFolder
import com.otusfoss.mail.core.mailbox.sharedFolders
import com.otusfoss.mail.core.settings.domain.SidebarPin
import com.otusfoss.mail.core.settings.domain.SidebarSection
import com.otusfoss.mail.feature.sidebar.presentation.KeysSaver
import com.otusfoss.mail.feature.sidebar.presentation.SidebarCounter
import com.otusfoss.mail.feature.sidebar.presentation.SidebarMailbox
import com.otusfoss.mail.feature.sidebar.presentation.sidebarMailboxes

/**
 * The scope's header over the pinned mailboxes and the user's shared folders, in the order and
 * layout the user chose. Tapping the header calls [onPickScope]. The [footer] stays at the bottom.
 */
@Composable
internal fun MailSidebar(
    state: SidebarState,
    current: SidebarPin?,
    content: SidebarContent,
    footer: @Composable () -> Unit,
    onPickScope: () -> Unit,
    onSettings: () -> Unit,
    onSelect: (SidebarPin) -> Unit,
) {
    val folders = content.folders
    val layout = content.behavior.sidebar.layout
    val inbox = content.behavior.list.inbox
    val findDates = content.behavior.read.findDates
    val views = content.views
    val mailboxes =
        remember(folders, inbox, layout, findDates, views) {
            sidebarMailboxes(folders, inbox, layout, findDates, views)
        }
    val shared = remember(folders) { sharedFolders(folders) }
    val pick = rememberSidebarPick(current, mailboxes, onSelect)
    val tree = rememberFolderTree(pick, content.counter, content.colorOf, content.onFolderActions)
    Sidebar(
        state,
        title = content.header.title,
        header = {
            SidebarHeader(
                content.header.title,
                content.header.avatars,
                pickLabel = "Show mail from",
                onPick = onPickScope,
                onSettings = onSettings,
                subtitle = content.header.subtitle,
            )
        },
        footer = footer,
    ) {
        // An account without folders, or nothing pinned, would leave a gap over nothing.
        val empty =
            setOfNotNull(
                SidebarSection.Folders.takeIf { shared.isEmpty() },
                SidebarSection.Mailboxes.takeIf { mailboxes.isEmpty() },
            )
        (layout.shown - empty).forEachIndexed { index, section ->
            Spacer(Modifier.height(if (index == 0) Spacing.l else Spacing.xl))
            when (section) {
                SidebarSection.Mailboxes -> {
                    SidebarMailboxList(
                        mailboxes,
                        layout.mailboxes,
                        pick.inMailboxes,
                        content.counter,
                        content.colorOf,
                        pick::selectInMailboxes,
                    )
                }

                SidebarSection.Folders -> {
                    tree.Rows(shared)
                }
            }
        }
    }
}

/** The folder tree, folding parents the user collapsed; [pick] marks its selected row. */
@Composable
private fun rememberFolderTree(
    pick: SidebarPick,
    counter: SidebarCounter,
    colorOf: (SharedFolder) -> String?,
    onActions: (SharedFolder) -> Unit,
): SidebarFolderTree {
    var collapsed by rememberSaveable(stateSaver = KeysSaver) { mutableStateOf(emptySet<List<String>>()) }
    return SidebarFolderTree(
        collapsed,
        onCollapse = { key, collapse -> collapsed = if (collapse) collapsed + setOf(key) else collapsed - setOf(key) },
        pick.inTree,
        counter,
        colorOf,
        pick::selectInTree,
        onActions = onActions,
    )
}

@Composable
private fun rememberSidebarPick(
    current: SidebarPin?,
    mailboxes: List<SidebarMailbox>,
    onSelect: (SidebarPin) -> Unit,
): SidebarPick {
    val pickedInTree = rememberSaveable { mutableStateOf(false) }
    return SidebarPick(current, mailboxes.any { it.pin == current }, pickedInTree, onSelect)
}

/**
 * A pinned folder shows both as a mailbox and in the folder tree; only the list the user tapped it
 * in marks it selected, and the mailbox wins when the page opened some other way.
 */
private class SidebarPick(
    current: SidebarPin?,
    pinned: Boolean,
    private val pickedInTree: MutableState<Boolean>,
    private val onSelect: (SidebarPin) -> Unit,
) {
    private val inBoth = pinned && current is SidebarPin.Folder
    val inTree: SidebarPin? = current.takeUnless { inBoth && !pickedInTree.value }
    val inMailboxes: SidebarPin? = current.takeUnless { inBoth && pickedInTree.value }

    fun selectInTree(page: SidebarPin) {
        pickedInTree.value = true
        onSelect(page)
    }

    fun selectInMailboxes(page: SidebarPin) {
        pickedInTree.value = false
        onSelect(page)
    }
}
