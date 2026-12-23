package com.otusfoss.mail.feature.outofoffice.presentation.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.retain.RetainedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_beach_access
import com.otusfoss.core.designsystem.resources.symbol_calendar_month
import com.otusfoss.core.designsystem.shared.input.elements.MultilineField
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.settings.components.DependentSettings
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.components.SettingToggleRow
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.mail.core.messages.presentation.components.mailToday
import com.otusfoss.mail.core.text.accountLabel
import com.otusfoss.mail.feature.outofoffice.presentation.OUT_OF_OFFICE
import com.otusfoss.mail.feature.outofoffice.presentation.OutOfOfficeState
import com.otusfoss.mail.feature.outofoffice.presentation.ReplyAccount
import com.otusfoss.mail.feature.outofoffice.presentation.components.ReplyDatesSheet
import com.otusfoss.mail.feature.outofoffice.presentation.days

/** One account's automatic reply. Every change saves at once, the message after a pause or on leaving. */
@Composable
fun OutOfOfficeReplyScreen(
    state: OutOfOfficeState,
    account: ReplyAccount,
    dates: DateFormatter,
    onBack: () -> Unit,
) {
    val reply = account.reply
    var pickingDates by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state, account.id) { state.checkRules(account.id) }
    // A rotation recreates the page without the user leaving it.
    RetainedEffect(state, account.id) { onRetire { state.leave(account.id) } }
    Subpage(OUT_OF_OFFICE, onBack) {
        accountLabel(listOf(account.name), state.accounts.size)?.let {
            Text(it, Modifier.padding(horizontal = PageTokens.textInset).semantics { heading() }, OtusColors.text2)
        }
        ReplySwitch(state, account)
        SettingRow("Dates", { pickingDates = true }, icon = Res.drawable.symbol_calendar_month) {
            ValueButton(reply.days(dates))
        }
        MultilineField(
            "Message",
            reply.message,
            { state.type(account.id, it) },
            placeholder = "Write your reply",
        )
    }
    if (pickingDates) {
        ReplyDatesSheet(
            reply,
            dates,
            onDone = { firstDay, lastDay -> state.setDays(account.id, firstDay, lastDay) },
            onDismiss = { pickingDates = false },
        )
    }
}

/** The reply's switch, which waits for a message and for rules that can run beside the reply. */
@Composable
private fun ReplySwitch(
    state: OutOfOfficeState,
    account: ReplyAccount,
) {
    val on = account.reply.isOn(mailToday())
    val missing =
        when {
            on -> null
            account.id in state.blocked -> "Your folder rules would stop"
            account.reply.message.isBlank() -> "Write a message to turn this on"
            else -> null
        }
    DependentSettings(enabled = missing == null) {
        SettingToggleRow(
            "Send automatic reply",
            on,
            { state.turn(account.id, it) },
            description = missing,
            icon = Res.drawable.symbol_beach_access,
        )
    }
}
