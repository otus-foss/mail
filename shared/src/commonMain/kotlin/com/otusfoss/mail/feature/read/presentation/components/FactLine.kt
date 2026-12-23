package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntSize
import com.otusfoss.core.designsystem.mail.read.components.ContextLine
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.resources.symbol_folder
import com.otusfoss.core.designsystem.resources.symbol_newspaper
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.theme.motion.MotionCurve
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.ShownFolders
import com.otusfoss.mail.feature.read.presentation.ReadSheet

/**
 * The line that says what [page] is about. Where one kind of [fact] takes the place of another, the
 * two cross-fade while the line's room follows.
 */
@Composable
internal fun FactLine(
    lines: PageLines,
    page: MailMessage,
    fact: PageFact,
) {
    val appear = fadeIn(motionTween(curve = MotionCurve.Enter))
    val leave = fadeOut(motionTween(curve = MotionCurve.Exit))
    val resize = motionTween<IntSize>()
    AnimatedContent(
        fact,
        transitionSpec = {
            // A line changes its own size, as it does on its own.
            val same = initialState.kind == targetState.kind
            appear togetherWith leave using SizeTransform { _, _ -> if (same) snap() else resize }
        },
        contentAlignment = Alignment.TopCenter,
        label = "Fact",
        contentKey = { it.kind },
    ) { shown ->
        when (shown) {
            is PageFact.Code -> CodeLine(lines, page, shown.code)
            is PageFact.Parcel -> ParcelLine(lines, page, shown)
            is PageFact.Invite -> PageInviteLine(lines, shown.card)
            is PageFact.Date -> DateLine(lines, shown)
            is PageFact.Newsletter -> NewsletterLine(shown)
            is PageFact.AlsoIn -> AlsoInLine(shown.folders) { lines.state.sheet = ReadSheet.Folders }
        }
    }
}

/** What a line shows one of at a time: the kind of fact, and for a date the date itself. */
private val PageFact.kind: Any get() = if (this is PageFact.Date) dated else this::class

/**
 * A mailing list with Unsubscribe, then "Unsubscribed" with "Archive 12" for its older mail. One line
 * draws both, so the second tap of a double tap does not archive.
 */
@Composable
private fun NewsletterLine(newsletter: PageFact.Newsletter) {
    val left = newsletter.left
    ContextLine(
        if (left) Res.drawable.symbol_check else Res.drawable.symbol_newspaper,
        if (left) "Unsubscribed" else newsletter.title,
        action = UiAction(if (left) "Archive ${newsletter.older}" else "Unsubscribe", onClick = newsletter.onAction),
    )
}

@Composable
private fun AlsoInLine(
    folders: ShownFolders,
    onClick: () -> Unit,
) {
    val start = if (folders.also) "Also in" else "In"
    ContextLine(
        Res.drawable.symbol_folder,
        "$start ${folderNames(folders.folders).joinToString { it.path.last() }}",
        open = false,
        onClickLabel = "Show the folders",
        onClick = onClick,
    )
}
