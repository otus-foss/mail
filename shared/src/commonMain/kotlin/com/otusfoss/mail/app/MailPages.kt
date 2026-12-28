package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.otusfoss.core.designsystem.shared.settings.components.LocalFoundSetting
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.within
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.core.settings.presentation.FolderPillOption
import com.otusfoss.mail.feature.folders.presentation.FoldersState
import com.otusfoss.mail.feature.folders.presentation.LabeledCopies
import com.otusfoss.mail.feature.inbox.domain.ListKind
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.inbox.presentation.ListBase
import com.otusfoss.mail.feature.inbox.presentation.components.RestoredPlace
import com.otusfoss.mail.feature.inbox.presentation.folderPillOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job

/** The page for [page], which flashes the setting a settings search found there, if any. */
@Composable
internal fun MailPageContent(
    page: MailPage,
    states: MailStates,
    settings: SharedSettings,
    navigation: MailNavigation,
) {
    val found = navigation.found?.takeIf { it.page == page }?.setting
    CompositionLocalProvider(LocalFoundSetting provides found) {
        PageContent(page, states, settings, navigation)
    }
}

@Composable
private fun PageContent(
    page: MailPage,
    states: MailStates,
    settings: SharedSettings,
    navigation: MailNavigation,
) {
    val back = { navigation.back(page) }
    when (page) {
        MailPage.Inbox -> InboxPage(states, navigation)
        is MailPage.Compose -> ComposePage(page, states, back)
        is MailPage.WritingPage -> WritingPageContent(page, states, navigation, back)
        MailPage.OutOfOffice, is MailPage.OutOfOfficeReply -> OutOfOfficePages(page, states, navigation, back)
        is MailPage.SettingsPage -> SettingsPageContent(page, states, settings, navigation, back)
        is MailPage.AboutPage -> AboutPageContent(page, states, navigation, back)
        MailPage.Privacy, MailPage.AllowedSenders -> PrivacyPage(page, states, navigation, back)
        is MailPage.Pinned -> PinnedListPage(page, states, navigation)
        is MailPage.FolderMail -> FolderMailPage(page, states, navigation)
        is MailPage.View, is MailPage.ViewEditor -> ViewPages(page, states, navigation)
        MailPage.Subscriptions, is MailPage.SubscriptionMail -> SubscriptionPages(page, states, navigation)
        is MailPage.PersonMail -> PersonMailPage(page, states, navigation)
        MailPage.Contacts, is MailPage.Contact, is MailPage.ContactEditor -> ContactsPages(page, states, navigation)
    }
}

/** The messages [mailScope] loads, on [page], which [base] names. */
@Composable
internal fun FeedPage(
    page: MailPage,
    mailScope: MailScope,
    base: ListBase,
    states: MailStates,
    navigation: MailNavigation,
) {
    val screenScope = rememberCoroutineScope()
    // A scope of the feed's own, so a feed that another replaces, as after a rename, stops loading.
    val feedScope =
        remember(mailScope, base.ownSearch) {
            CoroutineScope(screenScope.coroutineContext + Job(screenScope.coroutineContext.job))
        }
    DisposableEffect(feedScope) { onDispose { feedScope.cancel() } }
    val feed = remember(feedScope) { states.list.feedOf(mailScope, feedScope, base.ownSearch) }
    RestoredPlace(feed.place)
    // The list of an earlier visit may show already, but the device's copy can be newer.
    LaunchedEffect(feed) { feed.refresh(cachedFirst = true) }
    ListPage(page, feed, base, states, navigation)
}

/** A folder page called [name], with the pills the user chose that its [kind] offers. */
internal fun MailStates.folderBase(
    name: String,
    kind: ListKind = ListKind.Folder,
): ListBase = ListBase.folder(name, behavior.behavior.list.pills, kind)

/**
 * Runs [leave] when the page's folders are [gone], such as after a delete or rename elsewhere,
 * once the folders of [accountId], or of every account without one, have loaded without failing.
 */
@Composable
internal fun LeaveWhenGone(
    folders: FoldersState,
    gone: Boolean,
    accountId: String? = null,
    leave: () -> Unit,
) {
    val settled = folders.settled(accountId)
    LaunchedEffect(settled, gone) { if (settled && gone) leave() }
}

@Composable
internal fun rememberMessageActions(
    states: MailStates,
    feed: InboxFeedState,
    navigation: MailNavigation,
): MessageActions =
    remember(states, feed, navigation) {
        states.list.messageActions(feed)
    }

/** The folder pills the loaded folders can fill, again whenever they change. */
@Composable
internal fun rememberFolderPills(states: MailStates): List<FolderPillOption> =
    remember(states.folders.all.accounts) { folderPillOptions(states.folders.all.accounts) }

/**
 * The feed's messages that the chosen "Show mail from" scope shows, with their other folders named,
 * again whenever messages, folders, or the scope change.
 */
@Composable
internal fun rememberLabeled(
    states: MailStates,
    feed: InboxFeedState,
): List<MailMessage> {
    val scope = states.mailScope
    val colors = states.folders.colors.colors to states.behavior.behavior.sidebar.layout.folderColors
    // A message that did not change, as when another sender's avatar arrives, keeps its copy.
    val copies = remember(states.folders.all.accounts, colors) { LabeledCopies() }
    return remember(feed.messages, scope, copies) { states.folders.filing.labeled(feed.messages.within(scope), copies) }
}
