package com.otusfoss.mail.feature.notifications.presentation.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_account_circle
import com.otusfoss.core.designsystem.resources.symbol_alternate_email
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.components.SettingsSection
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.mail.core.text.accountLabel
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviews
import com.otusfoss.mail.feature.notifications.domain.PreviewChoices
import com.otusfoss.mail.feature.notifications.presentation.NotificationSettingsState
import com.otusfoss.mail.feature.notifications.presentation.PreviewTarget
import com.otusfoss.mail.feature.notifications.presentation.addresses
import com.otusfoss.mail.feature.notifications.presentation.description
import com.otusfoss.mail.feature.notifications.presentation.sameLabel
import com.otusfoss.mail.feature.notifications.presentation.short
import com.otusfoss.mail.feature.notifications.presentation.title

/**
 * Previews per account and per address, each following the setting for all mail until the user
 * gives it its own. A row names the choice in use, and its button says whether that is
 * the "Same" or its "Own".
 */
@Composable
fun NotificationOverridesScreen(
    state: NotificationSettingsState,
    accounts: List<ConnectedAccount>,
    onBack: () -> Unit,
) {
    var editing by remember { mutableStateOf<PreviewTarget?>(null) }
    val previews = state.previews ?: PreviewChoices()
    Subpage("Accounts and addresses", onBack) {
        accounts.forEach { account ->
            SettingsSection(accountLabel(listOf(account.name), accounts.size)) {
                val login = previews.logins[account.id]
                SettingRow(
                    if (accounts.size > 1) "All mail of this account" else "All mail",
                    { editing = PreviewTarget.Login(account.id, account.name) },
                    description = previews.forLogin(account.id).short,
                    icon = Res.drawable.symbol_account_circle,
                ) { ValueButton(followed(login)) }
                account.addresses.forEach { address ->
                    val own = previews.forAddress(account.id, address)
                    SettingRow(
                        address,
                        { editing = PreviewTarget.Address(address, account.id) },
                        description = previews.forMail(account.id, listOf(address)).short,
                        icon = Res.drawable.symbol_alternate_email,
                    ) { ValueButton(followed(own)) }
                }
            }
        }
    }
    editing?.let { target ->
        val inherited =
            if (target is PreviewTarget.Address) {
                // Without a choice of its own, a wildcard of its domain may decide before the account does.
                target.apply(previews, null).forMail(target.loginId, listOf(target.address))
            } else {
                previews.all
            }
        ChoiceSheet(
            target.title,
            ChoiceOptions(
                listOf(null) + NotificationPreviews.entries,
                selected = target.current(previews),
                default = null,
            ),
            row = {
                it?.let { choice -> ChoiceRow(choice.title, choice.description) }
                    ?: ChoiceRow(previews.sameLabel(target, accounts), "Currently ${inherited.short}")
            },
            onSelect = { choice ->
                state.choosePreviews { target.apply(it, choice) }
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}

private fun followed(own: NotificationPreviews?): String = if (own == null) "Same" else "Own"
