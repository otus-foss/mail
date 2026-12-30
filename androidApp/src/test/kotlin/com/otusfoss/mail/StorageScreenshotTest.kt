package com.otusfoss.mail

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.mail.app.App
import com.otusfoss.mail.core.settings.domain.KeepMail
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.mailsettings.domain.StorageUse
import com.otusfoss.mail.feature.mailsettings.presentation.StorageState
import com.otusfoss.mail.feature.mailsettings.presentation.screens.StorageScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Settings › Mail behavior › Storage and its choice sheet, for Ada's and Grace's accounts. */
@RunWith(RobolectricTestRunner::class)
class StorageScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val ada = ConnectedAccount("ada", "ada@example.org", "ada@example.org", "example.org")
    private val grace = ConnectedAccount("grace", "grace@example.org", "grace@example.org", "example.org")
    private val sizes =
        mapOf(
            "ada" to StorageUse(mailBytes = 48L * MEGABYTE, attachmentBytes = 12L * MEGABYTE + MEGABYTE / 2),
            "grace" to StorageUse(mailBytes = 3L * MEGABYTE, attachmentBytes = 0),
        )

    @Test
    fun page() = shoot("storage")

    @Test
    fun pageLight() = shoot("storage_light", theme = ThemeBase.Light)

    @Test
    fun pageBlack() = shoot("storage_black", theme = ThemeBase.Black)

    @Test
    fun sheet() = shoot("storage_sheet", tap = grace.name)

    @Test
    fun sheetLight() = shoot("storage_sheet_light", theme = ThemeBase.Light, tap = grace.name)

    @Test
    fun sheetBlack() = shoot("storage_sheet_black", theme = ThemeBase.Black, tap = grace.name)

    @Test
    fun oneAccount() = shoot("storage_one_account", accounts = listOf(ada))

    @Test
    fun beforeTheSizesAreKnown() = shoot("storage_measuring", measured = null)

    @Test
    fun noAccounts() = shoot("storage_no_accounts", accounts = emptyList())

    @Test
    fun rowOnMailBehavior() {
        compose.show { App(services = FakeFolderServer().services()) }
        compose.openSettings()
        compose.tapRow("Mail behavior")
        compose.onNode(hasText("Storage") and hasClickAction()).performScrollTo()
        compose.screenshot("settings/storage_row")
    }

    @Test
    fun largeText() = shoot("storage_large_text", fontScale = 2f)

    private fun shoot(
        name: String,
        accounts: List<ConnectedAccount> = listOf(ada, grace),
        measured: Map<String, StorageUse>? = sizes,
        theme: ThemeBase = ThemeBase.Otus,
        fontScale: Float = 1f,
        tap: String? = null,
    ) {
        val behavior = MailBehaviorState(initial = MailBehavior(keepMail = mapOf("grace" to KeepMail.Year)))
        compose.show {
            val scope = rememberCoroutineScope()
            val state = remember { StorageState(behavior, { measured }, {}, scope) }
            val density = Density(LocalDensity.current.density, fontScale)
            CompositionLocalProvider(LocalDensity provides density) {
                OtusTheme(ThemeChoice(base = theme).palette) { StorageScreen(state, accounts, onBack = {}) }
            }
        }
        compose.waitForIdle()
        if (tap != null) compose.tapRow(tap)
        compose.screenshot("settings/$name")
    }

    private companion object {
        const val MEGABYTE = 1024L * 1024
    }
}
