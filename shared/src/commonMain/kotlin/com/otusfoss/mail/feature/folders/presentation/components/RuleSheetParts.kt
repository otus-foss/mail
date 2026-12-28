package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.mail.folders.components.RuleTag
import com.otusfoss.core.designsystem.shared.controls.elements.Chip
import com.otusfoss.core.designsystem.shared.controls.elements.ChipRole
import com.otusfoss.core.designsystem.shared.selection.components.PickMark
import com.otusfoss.core.designsystem.shared.selection.components.PickRow
import com.otusfoss.core.designsystem.shared.selection.components.PickStyle
import com.otusfoss.core.designsystem.shared.settings.components.SettingToggleRow
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.motion.MotionCurve
import com.otusfoss.core.designsystem.theme.motion.MotionSpeed
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.core.designsystem.theme.tokens.people.AvatarTokens
import com.otusfoss.mail.core.text.TYPING_PAUSE_MILLIS
import com.otusfoss.mail.feature.folders.domain.RuleCondition
import com.otusfoss.mail.feature.folders.presentation.RuleKind
import com.otusfoss.mail.feature.folders.presentation.RuleSuggestion
import com.otusfoss.mail.feature.folders.presentation.chipLine
import kotlinx.coroutines.delay

/** From, To, Subject, and Mailing list, with [kind] selected. */
@Composable
internal fun RuleKindChips(
    kind: RuleKind,
    onChoose: (RuleKind) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.inlineGap)) {
        RuleKind.entries.forEach { option ->
            Chip(option.label, { onChoose(option) }, selected = option == kind, role = ChipRole.Radio)
        }
    }
}

/** The suggestions, each with the avatar its chip shows, and [chosen] selected. */
@Composable
internal fun RuleSuggestionList(
    suggestions: List<RuleSuggestion>,
    chosen: RuleCondition?,
    onChoose: (RuleCondition) -> Unit,
) {
    if (suggestions.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(SheetTokens.rowPadding)) {
        suggestions.forEach { suggestion ->
            PickRow(
                suggestion.title,
                suggestion.subtitle,
                PickMark(suggestion.condition == chosen, style = PickStyle.Card),
                { onChoose(suggestion.condition) },
                leading = { ConditionAvatar(suggestion.condition, AvatarTokens.size) },
            )
        }
    }
}

/** The chip [condition] adds to the folder, under what it does. */
@Composable
internal fun RulePreview(
    folderName: String,
    condition: RuleCondition,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SheetTokens.rowPadding)) {
        Text(
            "New mail that matches goes to $folderName",
            color = OtusColors.text2,
            fontSize = SheetTokens.detailSize,
        )
        RuleTag(condition.chipLine())
    }
}

/** The number to show, which may still be the one counted for the rule asked before. */
internal data class ExistingCount(
    val shown: Int?,
    private val current: Boolean,
) {
    /** Whether mail may move: the number was counted for the rule on screen, and there is mail. */
    val movable: Boolean get() = current && (shown ?: 0) > 0
}

/** "Move the N that are already here", with the gap above it, which opens while [count] is more than zero. */
@Composable
internal fun MoveExistingSwitch(
    count: Int?,
    on: Boolean,
    modifier: Modifier = Modifier,
    onChange: (Boolean) -> Unit,
) {
    val found = count ?: 0
    // The row keeps its last number while it closes.
    var shown by remember { mutableIntStateOf(found) }
    if (found > 0) shown = found
    AnimatedVisibility(
        found > 0,
        enter = expandVertically(motionTween()) + fadeIn(motionTween(curve = MotionCurve.Enter)),
        exit = shrinkVertically(motionTween()) + fadeOut(motionTween(MotionSpeed.Fast, MotionCurve.Exit)),
    ) {
        SettingToggleRow(
            if (shown == 1) "Move the 1 that is already here" else "Move the $shown that are already here",
            on,
            onChange,
            modifier.padding(top = SheetTokens.gap),
            description = "From Inbox and Archive",
        )
    }
}

/**
 * How many Inbox and Archive messages [asked] matches, asked once changes pause; no number while
 * there is nothing to count or the server cannot tell. The last number stays until the next one is
 * known, so [MoveExistingSwitch] does not close and open with every change, but it moves nothing.
 */
@Composable
internal fun <T : Any> rememberExistingCount(
    asked: T?,
    count: suspend (T) -> Int?,
): ExistingCount {
    var found by remember { mutableStateOf<Pair<T, Int?>?>(null) }
    LaunchedEffect(asked) {
        if (asked == null) {
            found = null
        } else {
            delay(TYPING_PAUSE_MILLIS)
            found = asked to count(asked)
        }
    }
    return ExistingCount(found?.second, current = found != null && found?.first == asked)
}
