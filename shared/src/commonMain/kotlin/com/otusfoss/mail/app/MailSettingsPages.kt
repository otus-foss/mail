package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.otusfoss.core.accounts.presentation.screens.AccountSetupScreen
import com.otusfoss.core.avatar.ui.presentation.components.OwnAvatarEditor
import com.otusfoss.core.settings.presentation.components.SettingSpecRow
import com.otusfoss.core.settings.presentation.screens.ContributorsScreen
import com.otusfoss.core.settings.presentation.screens.SettingsScreen
import com.otusfoss.mail.feature.compose.presentation.components.SenderNameRows
import com.otusfoss.mail.feature.mailsettings.presentation.components.alertButtonsRow
import com.otusfoss.mail.feature.mailsettings.presentation.components.updateToastRow
import com.otusfoss.mail.feature.mailsettings.presentation.screens.FilterPanelSettingsScreen
import com.otusfoss.mail.feature.mailsettings.presentation.screens.StorageScreen
import com.otusfoss.mail.feature.notifications.presentation.screens.NotificationOverridesScreen
import com.otusfoss.mail.feature.notifications.presentation.screens.NotificationsScreen
import com.otusfoss.mail.feature.theme.presentation.screens.MailThemeScreen

/** Settings and its subpages. */
@Composable
internal fun SettingsPageContent(
    page: MailPage.SettingsPage,
    states: MailStates,
    settings: SharedSettings,
    navigation: MailNavigation,
    back: () -> Unit,
) {
    when (page) {
        MailPage.Settings -> SettingsIndex(states, settings, navigation)
        MailPage.EmailAccounts -> EmailAccountsPage(states, back)
        MailPage.Appearance -> AppearancePage(states, settings, navigation, back)
        MailPage.Behavior -> MailBehaviorPage(states, navigation, back)
        MailPage.Notifications, MailPage.NotificationOverrides -> NotificationPages(page, states, navigation, back)
        MailPage.SidebarSettings, MailPage.PinnedSettings -> SidebarSettingsPage(page, states, navigation, back)
        MailPage.ThemeSettings -> MailThemeScreen(settings.theme, onBack = back)
        MailPage.ActionBarSettings -> ActionBarSettingsPage(states, back)
        MailPage.FilterPanelSettings, MailPage.Storage -> FilterAndStoragePages(page, states, back)
        MailPage.MailListSettings -> MailListSettingsPage(states, back)
        MailPage.Folders, MailPage.Rules, is MailPage.FolderDetail -> FolderPages(page, states, navigation, back)
        MailPage.Contributors -> ContributorsScreen(states.contributors, onBack = back)
    }
}

@Composable
private fun SettingsIndex(
    states: MailStates,
    settings: SharedSettings,
    navigation: MailNavigation,
) {
    SettingsScreen(
        mailSettingsIndex(states, settings, navigation),
        onOpenNavigation = navigation.openSidebar,
    )
}

@Composable
private fun EmailAccountsPage(
    states: MailStates,
    back: () -> Unit,
) {
    val avatars = remember(states.ownAvatars) { MailAccountAvatars(states.ownAvatars) }
    val names = states.compose.senderNames
    LaunchedEffect(states.accounts.accounts) { names.load() }
    AccountSetupScreen(
        states.accounts,
        avatars,
        { accounts, email, onDismiss ->
            OwnAvatarEditor(states.ownAvatars, accounts.map { it.own }, email, onDismiss)
        },
        EMAIL_ACCOUNTS_TITLE,
        MailAccountService,
        onBack = back,
        avatarsNote = AVATARS_NOTE,
        removalLoss = { states.compose.lostWithAccount(it.id) },
    ) { SenderNameRows(names.identities(it.id), names::save) }
}

/** Folders & rules, and the pages it opens. */
@Composable
private fun FolderPages(
    page: MailPage,
    states: MailStates,
    navigation: MailNavigation,
    back: () -> Unit,
) {
    when (page) {
        is MailPage.FolderDetail -> FolderDetailPage(page, states, back)
        MailPage.Rules -> RulesPage(states, back)
        else -> FoldersPage(states, navigation, back)
    }
}

/** The Filter panel and Storage pages of Mail behavior, which open no page of their own. */
@Composable
private fun FilterAndStoragePages(
    page: MailPage,
    states: MailStates,
    back: () -> Unit,
) {
    if (page == MailPage.Storage) {
        StorageScreen(states.storage, states.accounts.accounts, onBack = back)
    } else {
        FilterPanelSettingsScreen(states.behavior, onBack = back)
    }
}

/** Notifications and its page of account and address previews; neither shows where pushes are unavailable. */
@Composable
private fun NotificationPages(
    page: MailPage,
    states: MailStates,
    navigation: MailNavigation,
    back: () -> Unit,
) {
    val notifications = states.notifications ?: return
    if (page == MailPage.NotificationOverrides) {
        NotificationOverridesScreen(notifications, states.accounts.accounts, onBack = back)
    } else {
        NotificationsScreen(
            notifications,
            states.accounts.accounts,
            onBack = back,
            buttons = { SettingSpecRow(alertButtonsRow(states.behavior)) },
            updates = { SettingSpecRow(updateToastRow(states.behavior)) },
        ) {
            navigation.go(MailPage.NotificationOverrides)
        }
    }
}

/** The accounts page's title, which the settings home and search also show. */
internal const val EMAIL_ACCOUNTS_TITLE = "Email accounts"

private const val AVATARS_NOTE = "Otus shows it wherever it marks which address a message was sent to."
