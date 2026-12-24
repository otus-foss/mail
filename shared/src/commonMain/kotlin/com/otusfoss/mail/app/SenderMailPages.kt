package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.SenderKey
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.presentation.ListBase

/** All mail from one person, opened from their sheet. */
@Composable
internal fun PersonMailPage(
    page: MailPage.PersonMail,
    states: MailStates,
    navigation: MailNavigation,
) {
    SenderMailPage(page, SenderKey(page.name, setOf(page.address)), states, navigation)
}

/** All mail filtered to [sender], in the login [accountId] if one is given, on [page], which leads back to its parent. */
@Composable
internal fun SenderMailPage(
    page: MailPage,
    sender: SenderKey,
    states: MailStates,
    navigation: MailNavigation,
    accountId: String? = null,
) {
    // Before the list, so its search and selection take back first.
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        onBackCompleted = { navigation.back(page) },
    )
    // With one account there is nothing to tell apart, so no account filter shows.
    val account = accountId.takeIf { states.accounts.accounts.size > 1 }
    val filters = InboxFilters(from = setOf(sender), account = account)
    FeedPage(
        page,
        MailScope.AllMail,
        ListBase.folder(sender.label, states.behavior.behavior.list.pills, startingFilters = filters),
        states,
        navigation,
    )
}
