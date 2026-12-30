package com.otusfoss.mail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.feedback.components.ToastHost
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.feature.outofoffice.domain.AccountReply
import com.otusfoss.mail.feature.outofoffice.domain.OutOfOfficeReply
import com.otusfoss.mail.feature.outofoffice.domain.OutOfOfficeRepository
import com.otusfoss.mail.feature.outofoffice.presentation.OutOfOfficeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.datetime.LocalDate

/** The out-of-office design's accounts, on a server that stores replies unless it [fails]. */
internal class OutOfOfficeScene(
    companyA: OutOfOfficeReply = AWAY,
    studioB: OutOfOfficeReply = OutOfOfficeReply(),
) : OutOfOfficeRepository {
    val stored = mutableMapOf("a" to companyA, "b" to studioB)
    var fails = false
    var keepsRules = true
    val toasts = ToastState()
    val dates = DateFormatter(DateFormatPreference.YearMonthDayDashes)
    val state = OutOfOfficeState(this, CoroutineScope(Dispatchers.Main), toasts) { TODAY }

    override suspend fun replies() =
        listOf(AccountReply("a", "Company A", stored["a"]), AccountReply("b", "Studio B", stored["b"]))

    override suspend fun reply(accountId: String) = stored[accountId]

    override suspend fun keepsRules(accountId: String) = keepsRules

    override suspend fun save(
        accountId: String,
        saved: OutOfOfficeReply,
        reply: OutOfOfficeReply,
    ): Boolean {
        if (!fails) stored[accountId] = reply
        return !fails
    }

    companion object {
        val TODAY = LocalDate(2026, 10, 30)
        val AWAY =
            OutOfOfficeReply(
                enabled = true,
                firstDay = TODAY,
                lastDay = LocalDate(2026, 11, 13),
                message =
                    "Thanks for your mail. I'm away until November 13 and will reply when I'm back.\n\n" +
                        "If it can't wait, write to sales@companya.example.\n\nAlex",
            )
    }
}

/** [content] as a page of the app in [base], on the design's day, with [toasts] at its foot. */
internal fun AndroidComposeTestRule<*, MainActivity>.showPage(
    base: ThemeBase = ThemeBase.Otus,
    toasts: ToastState = ToastState(),
    content: @Composable () -> Unit,
) {
    show {
        OtusTheme(palette(base)) {
            ProvideTextStyle(panelTextStyle()) {
                CompositionLocalProvider(LocalToday provides OutOfOfficeScene.TODAY) {
                    Box(Modifier.fillMaxSize()) {
                        content()
                        ToastHost(toasts, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
    }
    withStatusBar()
}
