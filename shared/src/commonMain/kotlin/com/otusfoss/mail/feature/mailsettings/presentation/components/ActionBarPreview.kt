package com.otusfoss.mail.feature.mailsettings.presentation.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBar
import com.otusfoss.core.designsystem.shared.actionbar.components.BarAction
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.theme.tokens.settings.PreviewTokens
import com.otusfoss.mail.core.messages.domain.ActionBarLayout
import com.otusfoss.mail.core.messages.domain.ActionBarPlace
import com.otusfoss.mail.core.messages.domain.BarSlot
import com.otusfoss.mail.core.messages.presentation.actions.buttonLabel
import com.otusfoss.mail.core.messages.presentation.actions.symbol

/**
 * [layout] as its bar shows it; each button runs [onSlot] with its slot instead of its action.
 * With [addSlot], a bar with room ends its secondary group in a plus for the next one.
 */
@Composable
internal fun ActionBarPreview(
    layout: ActionBarLayout,
    modifier: Modifier = Modifier,
    onSlot: (BarSlot) -> Unit = {},
    addSlot: Boolean = false,
) {
    val secondary =
        layout.secondary.mapIndexed { index, button ->
            BarAction(UiAction(button.buttonLabel(), button.symbol) { onSlot(BarSlot.Secondary(index)) })
        }
    ActionBar(
        BarAction(
            UiAction(layout.primary.buttonLabel(primary = true), layout.primary.symbol) { onSlot(BarSlot.Primary) },
        ),
        modifier,
        secondary = secondary,
        onAdd = { onSlot(BarSlot.Secondary(layout.secondary.size)) }.takeIf { addSlot },
        onSurface = true,
    )
}

/** The room around a bar's preview that stands in a sheet without a card. */
internal fun Modifier.sheetPreviewInset(): Modifier =
    padding(horizontal = PreviewTokens.sheetInset)
        .padding(top = PreviewTokens.sheetTop, bottom = PreviewTokens.sheetBottom)

internal val ActionBarPlace.title: String
    get() =
        when (this) {
            ActionBarPlace.Inbox -> "Message list"
            ActionBarPlace.Message -> "Open message"
            ActionBarPlace.Selection -> "Selected messages"
            ActionBarPlace.Compose -> "Writing"
            ActionBarPlace.Everywhere -> "Every screen"
        }

/** Where the bar shows, under the title of its settings card. */
internal val ActionBarPlace.description: String
    get() =
        when (this) {
            ActionBarPlace.Inbox -> "Inbox and folders"
            ActionBarPlace.Message -> "Reading one message"
            ActionBarPlace.Selection -> "After a long press"
            ActionBarPlace.Compose -> "New mail and replies"
            ActionBarPlace.Everywhere -> "Lists, messages, and writing"
        }
