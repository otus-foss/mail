package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.motion.MotionCurve
import com.otusfoss.core.designsystem.theme.motion.MotionSpeed
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.rows.EntryTokens
import com.otusfoss.core.designsystem.theme.tokens.rows.InboxTokens
import com.otusfoss.mail.core.messages.presentation.ListNudge

/**
 * The [notice] and the [nudge] card above the first row, which scroll with the rows. With neither it has no
 * height, and the list keeps it all the same: a row keeps its number, so a saved place comes back to the same
 * row after one of the two has come or gone, and a list at its top stays there and shows what arrives.
 */
@Composable
internal fun AboveRows(
    notice: String?,
    nudge: ListNudge?,
) {
    Column {
        Fading(notice) { ListNotice(it) }
        Fading(nudge) { ListNudgeCard(it, Modifier.padding(top = EntryTokens.gap)) }
    }
}

/**
 * [content] for [value], which fades in when it comes and fades out, still showing it, when it goes. The rows
 * make and take back its room as they glide to their new places; growing its height as well would make them
 * chase it and draw over it.
 */
@Composable
private fun <T : Any> Fading(
    value: T?,
    content: @Composable (T) -> Unit,
) {
    var last by remember { mutableStateOf(value) }
    if (value != null) last = value
    AnimatedVisibility(
        value != null,
        enter = fadeIn(motionTween(curve = MotionCurve.Enter)),
        exit = fadeOut(motionTween(MotionSpeed.Fast, MotionCurve.Exit)),
    ) { last?.let { content(it) } }
}

@Composable
private fun ListNotice(notice: String) {
    Text(
        notice,
        Modifier.padding(
            start = InboxTokens.pageInset + InboxTokens.rowPadding,
            top = EntryTokens.gap,
            end = InboxTokens.pageInset + InboxTokens.rowPadding,
        ),
        color = OtusColors.text2,
        fontSize = InboxTokens.metadataSize,
    )
}
