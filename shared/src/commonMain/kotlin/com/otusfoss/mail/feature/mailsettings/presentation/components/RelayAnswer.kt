package com.otusfoss.mail.feature.mailsettings.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.LocalContentColor
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_check_circle_fill
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetInset
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.pages.elements.ProblemNote
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.core.Sizes
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.core.designsystem.theme.typography.TypeScale
import com.otusfoss.mail.core.relay.domain.RelayHealthResult

/** What Test connection found, which unfolds under the form and folds away once the address changes. */
@Composable
internal fun RelayAnswer(result: RelayHealthResult?) {
    var last by remember { mutableStateOf(result) }
    if (result != null) last = result
    Collapsible(result != null) {
        when (last) {
            RelayHealthResult.Reachable -> Reachable()
            RelayHealthResult.NotARelay -> Problem("A server answered, but not as a relay does.")
            RelayHealthResult.Unreachable -> Problem("No relay answered at this address.")
            null -> Unit
        }
    }
}

@Composable
private fun Reachable() {
    Row(
        Modifier
            .sheetInset()
            .padding(vertical = SheetTokens.rowPadding)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(Spacing.iconGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides (FolderColor.Green.tint ?: OtusColors.text1)) {
            Symbol(Res.drawable.symbol_check_circle_fill, size = Sizes.iconSize)
        }
        Text("A relay answered at this address.", fontSize = TypeScale.label)
    }
}

@Composable
private fun Problem(text: String) {
    Row(Modifier.sheetRowInset().padding(vertical = SheetTokens.rowPadding)) { ProblemNote(text) }
}
