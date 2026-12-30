package com.otusfoss.mail.feature.onboarding.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.accounts.presentation.components.Provider
import com.otusfoss.core.accounts.presentation.components.ProvidersSheet

private val providers =
    listOf(
        Provider("Stalwart", "Thoroughly tested", "https://stalw.art"),
        Provider("Any other JMAP server", "Should work, not thoroughly tested", "https://jmap.io/software.html"),
    )

/** Core's providers sheet with the servers Mail connects to. */
@Composable
internal fun MailProvidersSheet(onDismiss: () -> Unit) {
    ProvidersSheet(providers, "IMAP and SMTP support is on the roadmap, but will always come second.", onDismiss)
}
