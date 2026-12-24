package com.otusfoss.mail.feature.outofoffice.presentation.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_account_circle
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.settings.components.SettingPageRow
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
    onBack: () -> Unit,
    onOpen: (ReplyAccount) -> Unit,
) {
    val today = mailToday()
    Subpage(OUT_OF_OFFICE, onBack) {
        Column {
            state.accounts.forEach { account ->
                SettingPageRow(
                    account.name,
                    { onOpen(account) },
                    description = account.reply.summary(dates, today),
                    icon = Res.drawable.symbol_account_circle,
                )
            }
        }
    }
}
