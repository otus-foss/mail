package com.otusfoss.mail.feature.outofoffice.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.people.components.ChipAvatar
import com.otusfoss.core.designsystem.shared.people.components.PersonAvatar
import com.otusfoss.core.designsystem.shared.people.components.PersonRow
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.people.AvatarTokens
import com.otusfoss.mail.core.messages.presentation.components.mailToday
import com.otusfoss.mail.feature.outofoffice.presentation.OUT_OF_OFFICE
import com.otusfoss.mail.feature.outofoffice.presentation.OutOfOfficeState
import com.otusfoss.mail.feature.outofoffice.presentation.ReplyAccount
import com.otusfoss.mail.feature.outofoffice.presentation.summary

/** Settings › Mail behavior › Out of office: every account that can reply; tapping one runs [onOpen]. */
@Composable
fun OutOfOfficeScreen(
    state: OutOfOfficeState,
    dates: DateFormatter,
    avatar: (ReplyAccount) -> ChipAvatar?,
    onBack: () -> Unit,
    onOpen: (ReplyAccount) -> Unit,
) {
    val today = mailToday()
    Subpage(OUT_OF_OFFICE, onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(PageTokens.rowGap)) {
            state.accounts.forEach { account ->
                PersonRow(
                    account.name,
                    account.reply.summary(dates, today),
                    { onOpen(account) },
                    missing = !account.reply.isOn(today),
                ) { avatar(account)?.let { PersonAvatar(it, AvatarTokens.menuSize) } }
            }
        }
    }
}
