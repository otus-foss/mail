package com.otusfoss.mail

import androidx.activity.compose.setContent
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.MailPlatform
import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.app.NightlyUpdates
import com.otusfoss.mail.feature.updates.domain.InstalledBuild
import com.otusfoss.mail.feature.updates.domain.NightlyBuild
import com.otusfoss.mail.feature.updates.domain.NightlyFeed
import com.otusfoss.mail.feature.updates.domain.ReleaseChannel
import com.otusfoss.mail.feature.updates.domain.UpdateInstaller
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The sidebar's build footer with a newer nightly out, the update sheet it opens, and the changelog. */
@RunWith(RobolectricTestRunner::class)
class UpdatesScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun openSidebar() {
        val feed =
            NightlyFeed {
                listOf(
                    NightlyBuild(
                        142,
                        "https://x/142.apk",
                        listOf("- feat(sidebar): show the owl", "- fix(read): keep the scroll on rotate"),
                        "2026-10-18",
                    ),
                    NightlyBuild(141, "https://x/141.apk", listOf("- feat(inbox): pin a folder"), "2026-10-17"),
                )
            }
        val nightly = NightlyUpdates(createFeed = { feed }, installer = UpdateInstaller { _, _, _ -> })
        val services = MailServices(host = MailPlatform(nightly))
        val build = InstalledBuild(ReleaseChannel.Nightly, "17.10.26", 141, "abc1234")
        compose.activity.setContent { App(services = services, build = build) }
        compose.onNodeWithContentDescription("Open navigation").performClick()
        compose.waitForNode(hasContentDescription(UPDATE_141))
    }

    @Test
    fun footerMarksANewerNightly() {
        openSidebar()
        compose.screenshot("settings/update_footer")
    }

    @Test
    fun updateSheet() {
        openSidebar()
        compose.onNodeWithContentDescription(UPDATE_141).performClick()
        compose.onNodeWithText("Show the owl").assertExists()
        compose.screenshot("settings/update_sheet")
    }

    @Test
    fun changelogSheet() {
        openSidebar()
        compose.onNodeWithContentDescription(UPDATE_141).performClick()
        compose.onNodeWithText("Changelog").performClick()
        compose.screenshot("settings/update_changelog")
    }

    private companion object {
        const val UPDATE_141 = "Update available, 17.10.26 installed"
    }
}
