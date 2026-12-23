package com.otusfoss.mail.feature.mailsettings.presentation.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.designsystem.shared.pages.components.PageNote
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.settings.presentation.components.SettingSections
import com.otusfoss.mail.feature.mailsettings.presentation.StorageState
import com.otusfoss.mail.feature.mailsettings.presentation.components.STORAGE_TITLE
import com.otusfoss.mail.feature.mailsettings.presentation.components.storageSettings

/** Settings › Mail behavior › Storage, as [storageSettings] lists it for [accounts]. */
@Composable
fun StorageScreen(
    state: StorageState,
    accounts: List<ConnectedAccount>,
    onBack: () -> Unit,
) {
    LaunchedEffect(state, accounts) { state.refresh() }
    Subpage(STORAGE_TITLE, onBack) {
        PageNote("All mail stays on the server.")
        // Sizes that wrap onto a second line open their space instead of jumping.
        Column(Modifier.animateContentSize(motionTween())) { SettingSections(storageSettings(state, accounts)) }
    }
}
