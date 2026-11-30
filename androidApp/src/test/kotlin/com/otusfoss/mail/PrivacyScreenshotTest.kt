package com.otusfoss.mail

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.core.avatar.IconSource
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.settings.domain.AvatarBehavior
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Settings › Privacy & security beyond its default page, which [PrivacySettingsTest] shoots: images
 * never loading with website icons on, an empty Allowed senders page, and the page's choice sheets.
 */
@RunWith(RobolectricTestRunner::class)
class PrivacyScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val behavior = MailBehaviorState()

    private val changed =
        MailBehaviorState(
            initial =
                MailBehavior(
                    read = ReadBehavior(remoteImages = RemoteImages.Never),
                    avatars = AvatarBehavior(websiteIcons = true, iconSource = IconSource.DuckDuckGo),
                ),
        )

    @Test
    fun neverLoadImagesWithWebsiteIcons() {
        compose.showSettingsPage(changed, "Privacy & security")
        compose.onNodeWithText("Icons from").performScrollTo()
        compose.screenshot("settings/privacy_changed")
    }

    @Test
    fun noAllowedSenders() {
        compose.showSettingsPage(behavior, "Privacy & security", "Allowed senders")
        compose.screenshot("settings/allowed_senders_empty")
    }

    @Test
    fun loadImagesSheet() {
        compose.showSettingsPage(behavior, "Privacy & security", "Load images")
        compose.screenshot("settings/privacy_images_sheet")
    }

    @Test
    fun photoDetailsSheet() {
        compose.showSettingsPage(behavior, "Privacy & security", "Photo details")
        compose.screenshot("settings/privacy_photos_sheet")
    }

    @Test
    fun presetSheet() {
        compose.showSettingsPage(behavior, "Privacy & security", "Preset")
        compose.screenshot("settings/privacy_preset_sheet")
    }

    @Test
    fun iconSourceSheet() {
        compose.showSettingsPage(changed, "Privacy & security", "Icons from")
        compose.screenshot("settings/privacy_icon_source_sheet")
    }
}
