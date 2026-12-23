package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_beach_access
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.messages.presentation.ListStrip
import com.otusfoss.mail.core.messages.presentation.components.mailToday
import com.otusfoss.mail.feature.outofoffice.presentation.screens.OutOfOfficeReplyScreen
import com.otusfoss.mail.feature.outofoffice.presentation.screens.OutOfOfficeScreen
import com.otusfoss.mail.feature.outofoffice.presentation.stripTexts
import com.otusfoss.mail.feature.outofoffice.presentation.summary

/** Settings › Mail behavior › Out of office, or one account's reply when [page] names it. */
@Composable
internal fun OutOfOfficePages(
    page: MailPage,
    states: MailStates,
    navigation: MailNavigation,
    onBack: () -> Unit,
) {
    LaunchedEffect(states.outOfOffice) { states.outOfOffice.refresh() }
    if (page is MailPage.OutOfOfficeReply) {
        OutOfOfficeReplyPage(page, states, onBack)
    } else {
        OutOfOfficePage(states, navigation, onBack)
    }
}

/** The accounts, or the reply itself when only one has it. */
@Composable
private fun OutOfOfficePage(
    states: MailStates,
    navigation: MailNavigation,
    onBack: () -> Unit,
) {
    val replies = states.outOfOffice
    val dates = LocalDateFormatter.current
    val avatars = remember(states.ownAvatars) { MailAccountAvatars(states.ownAvatars) }
    val only = replies.accounts.singleOrNull()
    if (only != null) {
        OutOfOfficeReplyScreen(replies, only, dates, onBack)
    } else {
        OutOfOfficeScreen(
            replies,
            dates,
            avatar = { reply ->
                states.accounts.accounts
                    .firstOrNull { it.id == reply.id }
                    ?.let(avatars::accountAvatar)
            },
            onBack = onBack,
        ) { navigation.go(MailPage.OutOfOfficeReply(it.id)) }
    }
}

/** One of several accounts' replies, once the replies have loaded. */
@Composable
private fun OutOfOfficeReplyPage(
    page: MailPage.OutOfOfficeReply,
    states: MailStates,
    onBack: () -> Unit,
) {
    val replies = states.outOfOffice
    val account = replies.accounts.firstOrNull { it.id == page.accountId } ?: return
    OutOfOfficeReplyScreen(replies, account, LocalDateFormatter.current, onBack)
}

/** What the Out of office row says; null while no account can reply, which hides the row. */
@Composable
internal fun outOfOfficeSummary(states: MailStates): String? =
    states.outOfOffice
        .takeIf { it.accounts.isNotEmpty() }
        ?.summary(LocalDateFormatter.current, mailToday())

/** The strips of the accounts in the chosen scope whose replies go out today. */
@Composable
internal fun outOfOfficeStrips(states: MailStates): List<ListStrip> {
    val replies = states.outOfOffice
    val today = mailToday()
    val scope = states.mailScope.accountId
    return replies.accounts
        .filter { (scope == null || it.id == scope) && it.reply.isSending(today) }
        .stripTexts(LocalDateFormatter.current, today)
        .map { (account, text) ->
            ListStrip(account.id, text, Res.drawable.symbol_beach_access, "Turn off") {
                replies.turn(account.id, on = false)
            }
        }
}
