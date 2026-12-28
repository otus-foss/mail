package com.otusfoss.mail.feature.onboarding.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_image
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.core.designsystem.resources.symbol_notifications_off
import com.otusfoss.core.designsystem.resources.symbol_photo_camera
import com.otusfoss.core.designsystem.resources.symbol_public
import com.otusfoss.core.designsystem.resources.symbol_smartphone
import com.otusfoss.core.designsystem.shared.controls.elements.ActionButton
import com.otusfoss.core.designsystem.shared.controls.elements.wideButtonSize
import com.otusfoss.core.designsystem.shared.onboarding.components.OnboardingStepBody
import com.otusfoss.core.designsystem.shared.onboarding.components.PresetCard
import com.otusfoss.core.designsystem.shared.onboarding.components.PresetChoice
import com.otusfoss.core.designsystem.shared.onboarding.components.PresetMark
import com.otusfoss.core.designsystem.shared.pages.components.pageCardInset
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.mail.core.messages.domain.DevicePrivacy
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.PhotoCleaning
import com.otusfoss.mail.core.settings.domain.PrivacyPreset
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.core.settings.presentation.title

/**
 * What [this] preset decides, read from the settings it fills in, so the marks cannot drift from
 * the preset: remote images, where sender icons come from, what alerts show, the details photos
 * keep, and, where [device] can do it, whether the screen stays out of screenshots. Each names its value
 * in a word.
 */
private fun PrivacyPreset.marks(device: DevicePrivacy): List<PresetMark> {
    val filled = applyTo(MailBehavior())
    val images = filled.read.remoteImages != RemoteImages.Never
    val icons = filled.avatars.websiteIcons
    val details = filled.write.photoCleaning != PhotoCleaning.Always
    val screenHidden = filled.privacy.screenSecurity
    return listOfNotNull(
        PresetMark(Res.drawable.symbol_image, images, "Images", if (images) "Contacts" else "Never"),
        PresetMark(Res.drawable.symbol_public, icons, "Icons", if (icons) filled.avatars.iconSource.name else "Off"),
        PresetMark(
            if (hidesAlertContent) Res.drawable.symbol_notifications_off else Res.drawable.symbol_notifications,
            on = true,
            "Alerts",
            if (hidesAlertContent) "Hidden" else "Shown",
        ),
        PresetMark(Res.drawable.symbol_photo_camera, details, "Photos", if (details) "Ask" else "Cleaned"),
        PresetMark(Res.drawable.symbol_smartphone, !screenHidden, "Screen", if (screenHidden) "Hidden" else "Shown")
            .takeIf { device.screen },
    )
}

/**
 * Picks the privacy preset to start from; [picked] is the name of the one picked. Picking one fills
 * in its settings at once, through [state] and [onPreset]; "See settings" picks the card too and
 * shows [settings], the rows it filled in, which change the saved settings directly. A card whose
 * settings were changed since says "Edited". The button names the pick, and waits for one.
 */
@Composable
internal fun ColumnScope.PrivacyStep(
    state: MailBehaviorState,
    device: DevicePrivacy,
    picked: String?,
    settings: @Composable () -> Unit,
    onPreset: (PrivacyPreset) -> Unit,
    onNext: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    val pick = { preset: PrivacyPreset ->
        // The open rows change the picked preset's settings, so another pick closes them.
        expanded = expanded.takeIf { it == preset.name }
        state.update(preset::applyTo)
        onPreset(preset)
    }
    val label = PrivacyPreset.entries.firstOrNull { it.name == picked }?.let { "Use ${it.title}" }
    OnboardingStepBody(
        "Choose your privacy",
        footer = {
            ActionButton(
                label ?: "Continue",
                onNext,
                Modifier.wideButtonSize(),
                primary = true,
                enabled = label != null,
            )
        },
    ) {
        Column(
            Modifier.pageCardInset().selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(PageTokens.floatInset),
        ) {
            PrivacyPreset.entries.forEach { preset ->
                val selected = picked == preset.name
                PresetCard(
                    PresetChoice(
                        preset.title,
                        preset.marks(device),
                        note = "Edited".takeIf { selected && preset.applyTo(state.behavior) != state.behavior },
                    ),
                    selected,
                    expanded = expanded == preset.name,
                    onSelect = { pick(preset) },
                    onExpandedChange = { open ->
                        if (open && !selected) pick(preset)
                        expanded = preset.name.takeIf { open }
                    },
                ) { settings() }
            }
        }
    }
}
