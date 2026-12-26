package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.theme.motion.LocalMotionScale
import com.otusfoss.core.designsystem.theme.motion.Motion
import com.otusfoss.core.designsystem.theme.motion.MotionCurve
import com.otusfoss.core.designsystem.theme.motion.MotionSpeed

/**
 * A place on the card above the bar for a [value], or for nothing. Where a value with another [key] takes
 * the place of the last one, the last one fades out before the new one fades in, while the place's top
 * edge follows, so what is under it holds still. A value with the same key changes in place and sizes itself.
 */
@Composable
internal fun <T : Any> DockSlot(
    value: T?,
    key: (T) -> Any,
    content: @Composable (T) -> Unit,
) {
    val motionScale = LocalMotionScale.current
    AnimatedContent(
        value,
        transitionSpec = {
            val same = initialState?.let(key) == targetState?.let(key)
            val fades = if (initialState == null || targetState == null) unfold(motionScale) else swap(motionScale)
            fades using SizeTransform { _, _ -> if (same) snap() else Motion.tween(scale = motionScale) }
        },
        contentAlignment = Alignment.BottomCenter,
        label = "Dock slot",
        contentKey = { it?.let(key) },
    ) { shown -> Box(Modifier.fillMaxWidth()) { if (shown != null) content(shown) } }
}

/** Something fades in as the place opens for it, or out as the place closes. */
private fun unfold(motionScale: Float): ContentTransform =
    fadeIn(Motion.tween(curve = MotionCurve.Enter, scale = motionScale)) togetherWith
        fadeOut(Motion.tween(curve = MotionCurve.Exit, scale = motionScale))

/** One list fades out before the next one fades in, since two on top of each other cannot be read. */
private fun swap(motionScale: Float): ContentTransform {
    val leave = Motion.millis(MotionSpeed.Quick, motionScale)
    val appear = Motion.millis(MotionSpeed.Fast, motionScale)
    return fadeIn(TweenSpec(appear, delay = leave, MotionCurve.Enter.easing)) togetherWith
        fadeOut(TweenSpec(leave, easing = MotionCurve.Exit.easing))
}
