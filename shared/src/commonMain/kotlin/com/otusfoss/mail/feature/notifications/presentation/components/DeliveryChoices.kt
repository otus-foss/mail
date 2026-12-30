package com.otusfoss.mail.feature.notifications.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.pages.components.acrossPageInset
import com.otusfoss.core.designsystem.shared.selection.components.PickMark
import com.otusfoss.core.designsystem.shared.selection.components.PickRow
import com.otusfoss.core.designsystem.shared.selection.components.PickStyle
import com.otusfoss.mail.feature.notifications.domain.suggested
import com.otusfoss.mail.feature.notifications.presentation.NotificationSettingsState
import com.otusfoss.mail.feature.notifications.presentation.choiceRow

/**
 * The services that can deliver new mail, as rows across a page to pick one from, with periodic
 * checks last. Until the user chooses, the one that suits [private] settings shows as chosen; it
 * takes effect only once the user taps a row or the step goes on.
 */
@Composable
fun DeliveryChoices(
    state: NotificationSettingsState,
    private: Boolean,
) {
    LaunchedEffect(state) { state.watch() }
    LaunchedEffect(state.distributors, private) { state.suggest(state.distributors.suggested(private)) }
    Column(Modifier.acrossPageInset().selectableGroup()) {
        (state.distributors + null).forEach { distributor ->
            val row = distributor.choiceRow(state.periodicChecks)
            PickRow(
                row.label,
                row.detail,
                PickMark(selected = distributor == state.shown, style = PickStyle.Check),
                onClick = { state.choose(distributor) },
            )
        }
    }
}
