package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.otusfoss.core.designsystem.mail.compose.elements.AddressPill
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_add
import com.otusfoss.core.designsystem.shared.controls.elements.IconButton
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.overlays.components.OptionsItem
import com.otusfoss.core.designsystem.shared.panels.components.ChipPlacement
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanel
import com.otusfoss.core.designsystem.shared.panels.components.PanelMotion
import com.otusfoss.core.designsystem.shared.panels.elements.PanelNavigation
import com.otusfoss.core.designsystem.shared.panels.elements.PanelTitle
import com.otusfoss.core.designsystem.shared.people.components.PersonAvatar
import com.otusfoss.core.designsystem.theme.tokens.layout.PanelTokens
import com.otusfoss.core.designsystem.theme.tokens.people.SenderTokens
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.core.messages.presentation.components.OptionsButton
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import com.otusfoss.mail.feature.compose.presentation.ComposeState

/**
 * The compose page's floating panel: Back and the [title], over pills for the address it is sent
 * from and for adding Cc, and a ⋯ menu of [options].
 * The [motion] grows it into everything the mail says about itself.
 * [onAddCc] is null once the Cc line shows. A long address fades out, so that the buttons stay in view.
 */
@Composable
internal fun ComposePanel(
    state: ComposeState,
    title: String,
    recentFrom: List<String>,
    onBack: () -> Unit,
    onAddCc: (() -> Unit)?,
    options: List<OptionsItem>,
    motion: PanelMotion = PanelMotion(),
) {
    ContextPanel(
        placement = ChipPlacement.Overlapping,
        navigation = { PanelNavigation("Back", onBack) },
        trailingAction = { OptionsButton(options) },
        chips = {
            fittedRow {
                item(FROM_PILL) { FromPill(state, recentFrom, Modifier.weight(1f, fill = false)) }
                if (onAddCc != null) {
                    item(CC_PILL) { IconButton("Add Cc", onAddCc) { Symbol(Res.drawable.symbol_add) } }
                }
            }
        },
        motion = motion,
    ) {
        PanelTitle(title, Modifier.padding(start = PanelTokens.titleStart))
    }
}

/** The address the draft is sent from, which opens the choice of all of them, the [recentFrom] ones first. */
@Composable
internal fun FromPill(
    state: ComposeState,
    recentFrom: List<String>,
    modifier: Modifier = Modifier,
) {
    val from = state.draft.from ?: return
    var choosing by remember { mutableStateOf(false) }
    Box(modifier) {
        AddressPill(
            from.address,
            "Send from ${from.address}. Change",
            { choosing = true },
            labelMaxWidth = Dp.Infinity,
        ) {
            PersonAvatar(from.chipAvatar, SenderTokens.avatarSize)
        }
        // The From address may be one the account no longer has, which leaves even a single one to pick.
        val others = state.identities.size > 1 || state.identities.any { it.sender.address != from.address }
        if (choosing && others) {
            FromDropdown(
                state.identities,
                state.accounts,
                recentFrom,
                from,
                onSelect = { identity: SendIdentity -> state.chooseFrom(identity) },
                onDismiss = { choosing = false },
            )
        }
    }
}

private const val FROM_PILL = "from"

private const val CC_PILL = "cc"
