package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.core.designsystem.resources.symbol_schedule
import com.otusfoss.core.designsystem.shared.actionbar.components.BarNotice
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.core.designsystem.theme.tokens.overlays.ActionBarTokens
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import org.jetbrains.compose.resources.DrawableResource

/** What Send will do beside sending: go at a scheduled time, and remind the user without a reply. */
@Composable
internal fun ComposeBarNotices(
    state: ComposeState,
    onChangeSchedule: () -> Unit,
    onChangeReminder: () -> Unit,
) {
    val dates = LocalDateFormatter.current
    ComposeBarNotice(Res.drawable.symbol_schedule, state.sendAt?.let(dates::scheduledLabel), onChangeSchedule)
    ComposeBarNotice(
        Res.drawable.symbol_notifications,
        state.reminder.remindAt?.let(dates::remindsLabel),
        onChangeReminder,
    )
}

/** A notice with [text] and the space below it, which folds away with its last text once that is null. */
@Composable
private fun ComposeBarNotice(
    icon: DrawableResource,
    text: String?,
    onChange: () -> Unit,
) {
    var shown by remember { mutableStateOf(text.orEmpty()) }
    if (text != null) shown = text
    Collapsible(expanded = text != null) {
        BarNotice(icon, shown, "Change", onChange, Modifier.padding(bottom = ActionBarTokens.gap))
    }
}
