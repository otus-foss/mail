package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.otusfoss.core.settings.presentation.components.ChoiceRowSpec
import com.otusfoss.core.settings.presentation.components.PageRowSpec
import com.otusfoss.core.settings.presentation.components.SettingRowSpec
import com.otusfoss.core.settings.presentation.components.SettingSpecRow
import com.otusfoss.core.settings.presentation.components.ToggleRowSpec
import com.otusfoss.mail.core.messages.domain.DevicePrivacy
import com.otusfoss.mail.core.settings.domain.PrivacyPreset
import com.otusfoss.mail.core.settings.domain.privacyPreset
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.mailsettings.presentation.components.privacyRows
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviews
import com.otusfoss.mail.feature.notifications.presentation.components.DeliveryChoices
import com.otusfoss.mail.feature.notifications.presentation.screens.deliveryLabel
import com.otusfoss.mail.feature.onboarding.presentation.components.OnboardingSlots
import com.otusfoss.mail.feature.onboarding.presentation.screens.OnboardingScreen
import com.otusfoss.mail.feature.theme.presentation.components.ThemeHueSlider

/**
 * Whether the first run shows. A device that has not finished it starts it once its saved
 * accounts have loaded and there are none. One that already has an account was set up before the
 * first run existed, so it counts as finished. Accounts that could not be read decide neither.
 */
@Composable
internal fun rememberOnboarding(
    states: MailStates,
    behavior: MailBehaviorState,
): Boolean {
    var started by rememberSaveable { mutableStateOf(false) }
    val accounts = states.accounts
    LaunchedEffect(accounts.loading, accounts.storageError) {
        val unknown = accounts.loading || accounts.storageError != null
        if (unknown || started || behavior.behavior.onboarded) return@LaunchedEffect
        if (accounts.accounts.isEmpty()) started = true else behavior.finishOnboarding()
    }
    return started && !behavior.behavior.onboarded
}

/**
 * Asks the device for permission to show alerts, which the platform's entry point provides around
 * [App]; null where there is nothing to ask, such as before Android 13 or once it is granted.
 */
val LocalAllowNotifications: ProvidableCompositionLocal<(() -> Unit)?> = staticCompositionLocalOf { null }

internal fun MailBehaviorState.finishOnboarding() = update { it.copy(onboarded = true) }

/**
 * The first run, with the privacy rows, delivery choices, and hue picker of the features that own
 * them. [LocalAllowNotifications] asks the device for permission to show alerts, where it needs
 * asking. [onAddAccount] runs once the first run has ended because the user wants another account.
 */
@Composable
internal fun OnboardingPage(
    states: MailStates,
    settings: SharedSettings,
    onAddAccount: () -> Unit,
) {
    val notifications = states.notifications
    OnboardingScreen(
        states.accounts,
        MailAccountService,
        states.behavior,
        settings.theme,
        OnboardingSlots(
            device = states.devicePrivacy,
            privacySettings = { FirstRunPrivacyRows(states.behavior, states.devicePrivacy) },
            onPreset = states::applyAlertPreset,
            delivery =
                notifications?.let {
                    { DeliveryChoices(it, private = states.behavior.behavior.privacyPreset() == PrivacyPreset.Private) }
                },
            deliveryLabel = notifications?.deliveryLabel,
            onDeliveryAccepted = { notifications?.useSuggestion() },
            allowNotifications = LocalAllowNotifications.current,
            themeControls = { onTry -> ThemeHueSlider(settings.theme.choice, onTry) },
        ),
        onAddAccount = {
            states.behavior.finishOnboarding()
            onAddAccount()
        },
        onFinish = states.behavior::finishOnboarding,
    )
}

/** Sets what new-mail alerts show to what [preset] asks for, where alerts can show mail at all. */
internal fun MailStates.applyAlertPreset(preset: PrivacyPreset) {
    val previews = if (preset.hidesAlertContent) NotificationPreviews.Hidden else NotificationPreviews.Device
    notifications?.choosePreviews { it.copy(all = previews) }
}

/**
 * The privacy settings inside a preset's card, without headings, explanations, or rows that open a
 * page, so the card stays a short list. Settings explains each of them.
 */
@Composable
fun FirstRunPrivacyRows(
    state: MailBehaviorState,
    device: DevicePrivacy,
) = privacyRows(state, device) {}
    .flatMap { it.rows }
    .filterNot { it is PageRowSpec }
    .map { it.titleOnly() }
    .forEach { key(it.title) { SettingSpecRow(it) } }

private fun SettingRowSpec.titleOnly(): SettingRowSpec =
    when (this) {
        is ToggleRowSpec -> ToggleRowSpec(title, checked, onCheckedChange, icon)
        is ChoiceRowSpec -> ChoiceRowSpec(title, value, sheet, icon = icon)
        else -> this
    }
