package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.retain.retain
import com.otusfoss.mail.feature.folders.presentation.RuleEditorState
import com.otusfoss.mail.feature.folders.presentation.ruleFolders
import com.otusfoss.mail.feature.folders.presentation.screens.RulesScreen

/** Settings › Rules, with each account's folders, by path, for the folder choices. */
@Composable
internal fun RulesPage(
    states: MailStates,
    back: () -> Unit,
) {
    LaunchedEffect(Unit) { states.folders.rules.refresh() }
    RulesScreen(
        states.retainRuleEditor(),
        folders = { accountId ->
            states.folders.all.accounts
                .firstOrNull { it.accountId == accountId }
                .ruleFolders(states.folders.colors::colorOf)
        },
        addressBook = states.addressBook,
        onBack = back,
    )
}

/** The rule editor of the page that calls this, with its open rule kept while the activity is recreated. */
@Composable
internal fun MailStates.retainRuleEditor(): RuleEditorState =
    retain { RuleEditorState(folders.rules, moveToasts.toasts) }
