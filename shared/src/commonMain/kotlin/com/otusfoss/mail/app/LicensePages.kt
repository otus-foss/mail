package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import com.otusfoss.core.settings.data.otusLicense
import com.otusfoss.core.settings.data.readSoftware
import com.otusfoss.core.settings.domain.Software
import com.otusfoss.core.settings.presentation.screens.LicenseScreen
import com.otusfoss.core.settings.presentation.screens.OtherSoftwareScreen
import com.otusfoss.core.settings.presentation.screens.SoftwareLicenseScreen
import com.otusfoss.mail.resources.Res

/** The license of Mail, the suite's shared page. */
@Composable
internal fun LicensePage(
    navigation: MailNavigation,
    back: () -> Unit,
) {
    LicenseScreen(
        ::otusLicense,
        SOURCE_CODE,
        onOtherSoftware = { navigation.go(MailPage.OtherSoftware) },
        onBack = back,
    )
}

@Composable
internal fun OtherSoftwarePage(
    navigation: MailNavigation,
    back: () -> Unit,
) {
    OtherSoftwareScreen(::otherSoftware, onOpen = { navigation.go(MailPage.SoftwareLicense(it)) }, onBack = back)
}

@Composable
internal fun SoftwareLicensePage(
    page: MailPage.SoftwareLicense,
    back: () -> Unit,
) {
    SoftwareLicenseScreen(page.name, ::otherSoftware, onBack = back)
}

/** What this build contains, which `./gradlew updateOtherSoftware` lists for Android and iOS apart. */
private suspend fun otherSoftware(): List<Software> =
    readSoftware(Res.readBytes("files/other_software.json").decodeToString())

private const val SOURCE_CODE = "https://github.com/otus-foss/mail"
