package com.otusfoss.mail.feature.sidebar.presentation.components

import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.SharedFolder
import com.otusfoss.mail.core.messages.presentation.ScopeHeader
import com.otusfoss.mail.core.settings.domain.InboxContents
import com.otusfoss.mail.core.settings.domain.SidebarLayout
import com.otusfoss.mail.feature.sidebar.presentation.SidebarCounter
import com.otusfoss.mail.feature.sidebar.presentation.SidebarView

/**
 * What the sidebar shows for the chosen "Show mail from" scope: its [folders], the user's
 * [layout], the folders the Inbox lists ([inbox]), the scope's [header], the [counter] beside each
 * mailbox, each shared folder's color, what a long press on a folder opens, and the saved [views].
 */
internal class SidebarContent(
    val folders: List<AccountFolders>,
    val layout: SidebarLayout,
    val inbox: InboxContents,
    val header: ScopeHeader,
    val counter: SidebarCounter,
    val colorOf: (SharedFolder) -> String?,
    val onFolderActions: (SharedFolder) -> Unit,
    val views: List<SidebarView> = emptyList(),
)
