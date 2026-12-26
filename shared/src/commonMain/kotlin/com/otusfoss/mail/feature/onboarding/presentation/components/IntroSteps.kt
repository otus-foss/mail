package com.otusfoss.mail.feature.onboarding.presentation.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.otusfoss.core.accounts.presentation.components.PROVIDERS_LABEL
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.onboarding.components.OnboardingAnswer
import com.otusfoss.core.designsystem.shared.onboarding.components.OnboardingAnswers
import com.otusfoss.core.designsystem.shared.onboarding.components.OnboardingHeroBody

/**
 * The first step: what Otus is in one line, the one button that starts the account setup, and a
 * second that says which servers it works with.
 */
@Composable
internal fun ColumnScope.WelcomeStep(onNext: () -> Unit) {
    var providers by rememberSaveable { mutableStateOf(false) }
    OnboardingHeroBody(
        "Otus Mail",
        UiAction("Connect an account", onClick = onNext),
        body = "Connects straight to your own JMAP server.",
        link = UiAction(PROVIDERS_LABEL) { providers = true },
    )
    if (providers) MailProvidersSheet { providers = false }
}

/**
 * The last step: what every step was answered with, then the button that finishes the first run.
 * [onAddAccount] finishes it too, and goes on to where accounts are added.
 */
@Composable
internal fun ColumnScope.ReadyStep(
    answers: List<OnboardingAnswer>,
    onAddAccount: () -> Unit,
    onFinish: () -> Unit,
) {
    OnboardingHeroBody(
        "You're set",
        UiAction("Open inbox", onClick = onFinish),
        secondary = UiAction("Add another account", onClick = onAddAccount),
    ) { OnboardingAnswers(answers) }
}
