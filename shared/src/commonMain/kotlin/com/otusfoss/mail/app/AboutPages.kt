package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import com.otusfoss.core.settings.presentation.screens.ChangelogScreen
import com.otusfoss.core.settings.presentation.screens.ContributorsScreen
import com.otusfoss.mail.resources.Res

/** The pages at the end of Settings, which are about Mail itself. */
@Composable
internal fun AboutPageContent(
    page: MailPage.AboutPage,
    states: MailStates,
    navigation: MailNavigation,
    back: () -> Unit,
) {
    when (page) {
        MailPage.Changelog -> ChangelogScreen(::changelogFile, onBack = back)
        MailPage.Contributors -> ContributorsScreen(states.contributors, onBack = back)
        MailPage.License -> LicensePage(navigation, back)
        MailPage.OtherSoftware -> OtherSoftwarePage(navigation, back)
        is MailPage.SoftwareLicense -> SoftwareLicensePage(page, back)
    }
}

/** Every change in this build, which Core's `tools/app_changelog.py` writes; see docs/settings.md. */
internal suspend fun changelogFile(): String = Res.readBytes("files/changelog.txt").decodeToString()
