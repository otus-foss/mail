package com.otusfoss.mail.feature.onboarding.presentation.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_mail
import com.otusfoss.core.designsystem.shared.controls.elements.ActionButton
import com.otusfoss.core.designsystem.shared.controls.elements.TextLink
import com.otusfoss.core.designsystem.shared.onboarding.components.NotificationStack
import com.otusfoss.core.designsystem.shared.onboarding.components.OnboardingStepBody

/**
 * Shows what an alert looks like, picks how new mail reaches the device in [delivery], then asks
 * for the permission to show alerts through [onAllow], where the device needs asking. The step's
 * main button agrees to the service shown as chosen, so it runs [onAccept] first; Not now only
 * moves on.
 */
@Composable
internal fun ColumnScope.NotificationsStep(
    delivery: @Composable () -> Unit,
    onAllow: (() -> Unit)?,
    onAccept: () -> Unit,
    onNext: () -> Unit,
) {
    OnboardingStepBody(
        "Get mail as it arrives",
        footer = {
            if (onAllow == null) {
                ActionButton(
                    "Continue",
                    {
                        onAccept()
                        onNext()
                    },
                    Modifier.fillMaxWidth(),
                    primary = true,
                )
            } else {
                ActionButton(
                    "Allow notifications",
                    {
                        onAllow()
                        onAccept()
                        onNext()
                    },
                    Modifier.fillMaxWidth(),
                    primary = true,
                )
                TextLink("Not now", onNext, Modifier.align(Alignment.CenterHorizontally))
            }
        },
    ) {
        Spacer(Modifier.weight(1f))
        NotificationStack(Res.drawable.symbol_mail, "Otus", "Welcome to Otus Mail!")
        Spacer(Modifier.weight(1f))
        delivery()
    }
}
