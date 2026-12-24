package com.otusfoss.mail.feature.theme.presentation.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_info
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.PageNotice
import com.otusfoss.core.designsystem.shared.pages.components.pageCardInset
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.settings.presentation.title
import com.otusfoss.mail.feature.theme.presentation.LowContrast
import com.otusfoss.mail.feature.theme.presentation.lowContrast
import com.otusfoss.mail.feature.theme.presentation.readable
import kotlin.math.floor

/**
 * Warns on the Theme page while pairs of the user's colors in [choice] are hard to read, such as "Low
 * contrast: Muted text on page. 2.1:1, needs 4.5:1. 2 more". It names the worst pair and counts the
 * rest. Fix runs [onFix] with the same theme made readable, where moving the texts and accents is
 * enough for that. It shows nothing while every pair reads well.
 */
@Composable
fun LowContrastWarning(
    choice: ThemeChoice,
    onFix: (ThemeChoice) -> Unit,
    modifier: Modifier = Modifier,
) {
    val issues = remember(choice) { choice.lowContrast() }
    val worst = issues.firstOrNull() ?: return
    val fixed = remember(choice) { choice.readable().takeIf { it.lowContrast().isEmpty() } }
    PageNotice(
        Res.drawable.symbol_info,
        lowContrastText(worst, more = issues.size - 1),
        action = fixed?.let { UiAction("Fix") { onFix(it) } },
        modifier = modifier.pageCardInset().padding(top = PageTokens.rowGap),
    )
}

/** What [issue] is, the ratio it reaches, and the one it needs, then how many [more] there are. */
internal fun lowContrastText(
    issue: LowContrast,
    more: Int,
): String =
    listOfNotNull(
        "Low contrast: ${issue.foreground.title} on ${issue.background.title.lowercase()}",
        "${ratioText(issue.ratio)}, needs ${ratioText(issue.required)}",
        "$more more".takeIf { more > 0 },
    ).joinToString(". ")

/**
 * [ratio] as WCAG writes it, such as "4.4:1" or "3:1". It rounds down, so a pair just below
 * 4.5:1 never reads as if it reached it.
 */
private fun ratioText(ratio: Float): String {
    val tenths = floor(ratio * TENTHS).toInt()
    val whole = tenths / TENTHS
    val fraction = tenths % TENTHS
    return if (fraction == 0) "$whole:1" else "$whole.$fraction:1"
}

private const val TENTHS = 10
