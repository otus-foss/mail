package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.otusfoss.mail.feature.folders.presentation.components.folderChoices
import com.otusfoss.mail.feature.folders.presentation.screens.RulesScreen

/** Settings › Rules, with each account's folders, by path, for the folder choices. */
@Composable
internal fun RulesPage(
    states: MailStates,
    back: () -> Unit,
) {
    LaunchedEffect(Unit) { states.folders.rules.refresh() }
    RulesScreen(
        states.folders.rules,
        folders = { accountId ->
            states.folders.all.accounts
                .firstOrNull { it.accountId == accountId }
                .folderChoices(states.folders.colors::colorOf)
        },
        addressBook = states.addressBook,
        onBack = back,
    )
}
