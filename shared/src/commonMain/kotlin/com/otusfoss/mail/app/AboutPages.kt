package com.otusfoss.mail.app

import androidx.compose.runtime.Composable

/** The pages at the end of Settings, which are about Mail itself. */
@Composable
internal fun AboutPageContent(
    page: MailPage.AboutPage,
    navigation: MailNavigation,
    back: () -> Unit,
) {
    when (page) {
        MailPage.License -> LicensePage(navigation, back)
        MailPage.OtherSoftware -> OtherSoftwarePage(navigation, back)
        is MailPage.SoftwareLicense -> SoftwareLicensePage(page, back)
    }
}
