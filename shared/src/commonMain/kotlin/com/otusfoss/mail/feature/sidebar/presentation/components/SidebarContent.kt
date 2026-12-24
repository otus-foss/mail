package com.otusfoss.mail.feature.sidebar.presentation.components

import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.SharedFolder
import com.otusfoss.mail.core.messages.presentation.ScopeHeader
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.feature.sidebar.presentation.SidebarCounter
import com.otusfoss.mail.feature.sidebar.presentation.SidebarView

/**
 * What the sidebar shows for the chosen "Show mail from" scope: its [folders], the user's
 * [behavior] settings, which choose its pins and what the Inbox counts, the scope's [header], the
 * [counter] beside each mailbox, each shared folder's color, what a long press on a folder opens,
 * and the saved [views].
 */
internal class SidebarContent(
    val folders: List<AccountFolders>,
    val behavior: MailBehavior,
    val header: ScopeHeader,
    val counter: SidebarCounter,
    val colorOf: (SharedFolder) -> String?,
    val onFolderActions: (SharedFolder) -> Unit,
    val views: List<SidebarView> = emptyList(),
)
