package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.otusfoss.mail.feature.folders.presentation.screens.FoldersScreen

/** Settings › Folders & rules with each folder's rules. */
@Composable
internal fun FoldersPage(
    states: MailStates,
    navigation: MailNavigation,
    back: () -> Unit,
) {
    LaunchedEffect(Unit) { states.folders.rules.refresh() }
    FoldersScreen(
        states.folders.all,
        states.folders.colors,
        states.folders.rules,
        known = states::knownAddresses,
        onBack = back,
        onOpenRules = { navigation.go(MailPage.Rules) },
    ) { navigation.go(MailPage.FolderDetail(it.accountId, it.id, it.sharedIn)) }
}
