package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.otusfoss.mail.core.mailbox.folderTree
import com.otusfoss.mail.core.mailbox.pathText
import com.otusfoss.mail.feature.folders.presentation.components.FolderChoice
import com.otusfoss.mail.feature.folders.presentation.screens.RulesScreen

/** Settings › Rules, with each account's folders, by path, for the folder choices. */
@Composable
internal fun RulesPage(
    states: MailStates,
    navigation: MailNavigation,
    back: () -> Unit,
) {
    LaunchedEffect(Unit) { states.folders.rules.refresh() }
    RulesScreen(
        states.folders.rules,
        folders = { accountId ->
            states.folders.all.accounts
                .firstOrNull { it.accountId == accountId }
                ?.let { account -> folderTree(account.folders, account.readLaterId) }
                .orEmpty()
                .map { FolderChoice(it.folder.id, it.path.pathText()) }
        },
        onOpenFolder = { accountId, folderId -> navigation.go(MailPage.FolderDetail(accountId, folderId)) },
        onBack = back,
    )
}
