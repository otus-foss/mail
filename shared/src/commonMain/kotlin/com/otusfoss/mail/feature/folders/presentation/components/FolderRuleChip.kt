package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.mail.folders.components.RuleChip
import com.otusfoss.core.designsystem.mail.folders.components.RuleChipGroup
import com.otusfoss.mail.feature.folders.domain.FolderRule
import com.otusfoss.mail.feature.folders.presentation.chipTexts

/** One rule as a full-width chip, or an "All of" group when it has several conditions. */
@Composable
internal fun FolderRuleChip(
    rule: FolderRule,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val lines = rule.chipTexts().map { it.chipLine() }
    val wide = modifier.fillMaxWidth()
    if (rule.isGroup) {
        RuleChipGroup("ALL OF", lines, wide, onClick)
    } else {
        RuleChip(lines.single(), wide, onClick = onClick)
    }
}
