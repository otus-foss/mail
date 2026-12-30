package com.otusfoss.mail.feature.theme.presentation

import androidx.compose.ui.graphics.Color
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.core.designsystem.theme.colors.ThemeColor
import com.otusfoss.core.designsystem.theme.colors.get
import com.otusfoss.core.designsystem.theme.colors.hslColor
import com.otusfoss.core.designsystem.theme.colors.toHsl
import com.otusfoss.mail.feature.theme.domain.RampColor
import com.otusfoss.mail.feature.theme.domain.ThemeRamp

/**
 * A new custom theme in [ramp]'s colors, made from Light or Otus and selected, with [ramp]'s
 * accent, and made [readable]. The user's other themes stay as they are.
 */
fun ThemeChoice.withRamp(ramp: ThemeRamp): ThemeChoice =
    ramp.themeColors
        .fold(withBase(if (ramp.light) ThemeBase.Light else ThemeBase.Otus)) { choice, (color, value) ->
            choice.withColor(color, value.toColor())
        }.withAccent(ramp.accent.toColor())
        .readable()

/**
 * These colors with every text and accent that [lowContrast] finds hard to read moved away from the
 * surfaces, a step at a time, until each pair reaches the ratio it needs. Colors that read well stay
 * as they are.
 */
fun ThemeChoice.readable(): ThemeChoice {
    var choice = this
    repeat(MAX_STEPS) {
        val failing = choice.lowContrast().map { it.foreground }.toSet()
        if (failing.isEmpty()) return choice
        choice = choice.clearer(failing)
    }
    return choice
}

/** The theme with each of [failing] a step lighter on a dark page, or darker on a light one. */
private fun ThemeChoice.clearer(failing: Set<ThemeColor>): ThemeChoice {
    val colors = palette
    val step = if (colors.isLight) -CLEARER_STEP else CLEARER_STEP
    // The accent gives its shades their colors, unless the user picked one of them.
    val ownShades = customColors.keys.any { it.isAccent }
    val (shades, texts) = failing.partition { it.isAccent && !ownShades }
    val stepped = texts.fold(this) { choice, color -> choice.withColor(color, colors[color].lighterBy(step)) }
    return if (shades.isEmpty()) stepped else stepped.withAccent(accent.lighterBy(step))
}

private fun Color.lighterBy(step: Float): Color {
    val (hue, saturation, lightness) = toHsl()
    return hslColor(hue, saturation, (lightness + step).coerceIn(0f, 1f))
}

private val ThemeRamp.themeColors: List<Pair<ThemeColor, RampColor>>
    get() =
        listOf(
            ThemeColor.Page to page,
            ThemeColor.Raised to raised,
            ThemeColor.Controls to controls,
            ThemeColor.Borders to borders,
            ThemeColor.Text to text,
            ThemeColor.SecondaryText to secondaryText,
            ThemeColor.MutedText to mutedText,
        )

private fun RampColor.toColor(): Color = hslColor(hue, saturation, lightness)

/** Enough steps to carry any color from mid grey to white or black. */
private const val MAX_STEPS = 40
private const val CLEARER_STEP = 0.03f
