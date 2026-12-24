package com.otusfoss.mail.feature.theme.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.controls.components.ButtonPair
import com.otusfoss.core.designsystem.shared.controls.components.SegmentedToggle
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.pages.components.pageCardInset
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.core.designsystem.shared.rows.elements.RowCaption
import com.otusfoss.core.designsystem.shared.settings.elements.HueSlider
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.core.designsystem.theme.colors.toHsl
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.settings.ThemeTokens
import com.otusfoss.mail.feature.theme.domain.themeRamp
import com.otusfoss.mail.feature.theme.presentation.withRamp

/**
 * Makes a set of theme colors from one hue on the Theme page. The slider picks the hue, starting
 * at [choice]'s accent. Once the user moves it, [onTry] gets each new set to preview, and a toggle for
 * dark or light mode and two buttons unfold: Shuffle draws another set from the same hue, and Apply
 * runs [onSelect] with the set as a new custom theme, so the user's own themes stay as they are.
 * Picking another theme folds them again and starts from that theme.
 */
@Composable
fun ThemeRampPicker(
    choice: ThemeChoice,
    onTry: (ThemeChoice) -> Unit,
    onSelect: (ThemeChoice) -> Unit,
    modifier: Modifier = Modifier,
) {
    var hue by rememberSaveable(choice) { mutableFloatStateOf(choice.accent.toHsl().hue) }
    var light by rememberSaveable(choice) { mutableStateOf(choice.palette.isLight) }
    var seed by rememberSaveable { mutableIntStateOf(0) }
    var touched by rememberSaveable(choice) { mutableStateOf(false) }
    val generated = remember(choice, hue, light, seed) { choice.withRamp(themeRamp(hue, light, seed)) }
    LaunchedEffect(generated, touched) { if (touched) onTry(generated) }
    Column(modifier) {
        RowCaption("Colors from one hue")
        RampHueSlider(hue, generated) {
            hue = it
            touched = true
        }
        Collapsible(touched) {
            Column(
                Modifier.pageCardInset().padding(vertical = PageTokens.rowGap / 2),
                verticalArrangement = Arrangement.spacedBy(PageTokens.rowGap),
            ) {
                SegmentedToggle(
                    MODE_OPTIONS,
                    selected = if (light) 1 else 0,
                    onSelect = { light = it == 1 },
                    track = OtusColors.bgDark,
                )
                ButtonPair(
                    secondary = UiAction("Shuffle") { seed++ },
                    primary = UiAction("Apply") { onSelect(generated) },
                )
            }
        }
    }
}

/**
 * The hue slider alone, for a page with no room for the rest, such as a first run. It starts at
 * [choice]'s accent and keeps [choice]'s dark or light mode; each hue the user picks goes to
 * [onTry] as a set of colors made from it, which the page previews and applies itself.
 */
@Composable
fun ThemeHueSlider(
    choice: ThemeChoice,
    onTry: (ThemeChoice) -> Unit,
    modifier: Modifier = Modifier,
) {
    var hue by rememberSaveable { mutableFloatStateOf(choice.accent.toHsl().hue) }
    val light = choice.palette.isLight
    val generated = remember(choice, hue, light) { choice.withRamp(themeRamp(hue, light, seed = 0)) }
    RampHueSlider(hue, generated, modifier) {
        hue = it
        onTry(choice.withRamp(themeRamp(it, light, seed = 0)))
    }
}

/** The hue slider of a page, whose track has the strength of [generated]'s accent. */
@Composable
private fun RampHueSlider(
    hue: Float,
    generated: ThemeChoice,
    modifier: Modifier = Modifier,
    onHue: (Float) -> Unit,
) {
    val (_, saturation, lightness) = generated.accent.toHsl()
    HueSlider(
        hue,
        onHue,
        "Base hue",
        modifier.pageCardInset().padding(vertical = ThemeTokens.sliderGap),
        saturation = saturation,
        lightness = lightness,
    )
}

private val MODE_OPTIONS = listOf("Dark mode", "Light mode")
