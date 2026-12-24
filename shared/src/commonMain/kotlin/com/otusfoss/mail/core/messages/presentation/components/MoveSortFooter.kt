package com.otusfoss.mail.core.messages.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetControlInset
import com.otusfoss.core.designsystem.shared.rows.elements.Caption
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.designsystem.shared.selection.components.ValuePicker
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.core.messages.presentation.SortChoice

/**
 * The condition a new rule will use, pinned below the folders while the sort pill is on. Nothing
 * while it is off.
 */
@Composable
internal fun MoveSortFooter(sorting: MoveSorting) {
    val future = sorting.future ?: return
    val rule = sorting.rule
    var choosing by rememberSaveable { mutableStateOf(false) }
    LineSlot(rule) { chosen -> NewRule(chosen, onChange = { choosing = true }) }
    if (choosing && rule != null) {
        ChoiceSheet(
            "Sort mail that…",
            ChoiceOptions(future.choices, rule),
            row = { ChoiceRow(it.value, it.detail, person = it.person?.namedByAddress, keyword = it.keyword) },
            onSelect = sorting.onChoose,
            onDismiss = { choosing = false },
            footnote = future.account?.let { "Becomes a rule in $it." },
        )
    }
}

@Composable
private fun NewRule(
    chosen: SortChoice,
    onChange: () -> Unit,
) {
    Column(
        Modifier.sheetControlInset().padding(bottom = SheetTokens.inset),
        verticalArrangement = Arrangement.spacedBy(SheetTokens.gap),
    ) {
        Caption("New rule", RowTextInset)
        ValuePicker(
            chosen.value,
            onChange,
            Modifier.fillMaxWidth(),
            keyword = chosen.keyword,
            avatar = chosen.person?.chipAvatar,
        )
    }
}
