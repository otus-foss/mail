package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.otusfoss.core.designsystem.shared.actionbar.components.barReach
import com.otusfoss.core.designsystem.shared.overlays.components.OptionsItem
import com.otusfoss.core.designsystem.shared.panels.components.GROWN_EXPANDED_STOP
import com.otusfoss.core.designsystem.shared.panels.components.PanelExpansion
import com.otusfoss.core.designsystem.shared.panels.components.PanelMotion
import com.otusfoss.core.designsystem.shared.panels.components.PanelScrim
import com.otusfoss.core.designsystem.shared.panels.components.grownPanelHeight
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.ReadLaterChange
import com.otusfoss.mail.core.messages.presentation.fullLabel

/**
 * The panel's [expansion], how pages [look], and its measured [height], which sets the expanded
 * stop.
 */
internal class ReadQuickView(
    val expansion: PanelExpansion,
    val look: ReadPageLook,
    val height: MutableState<Dp?>,
)

/** The [page] on screen, its short [date], and the ⋯ [menu]. */
internal class ReadTopText(
    val page: MailMessage,
    val date: String,
    val menu: List<OptionsItem>,
)

/**
 * The room the Read view's header takes: its full height for the mail on screen, [resting], and where it
 * ends now, at [bottom] pixels.
 */
@Stable
internal class HeaderRoom {
    var resting: Dp by mutableStateOf(0.dp)
    val bottom = mutableFloatStateOf(0f)
}

/**
 * The control panel over the page on screen, which shrinks as [collapse] says, and grows into the
 * quick view and every detail over a dim. Its height goes to [header], which the pages keep clear of.
 */
@Composable
internal fun ReadTop(
    parts: ReadParts,
    text: ReadTopText,
    quick: ReadQuickView,
    act: ReadLineActions,
    header: HeaderRoom,
    collapse: () -> Float,
) {
    val density = LocalDensity.current
    val page = text.page
    val expansion = quick.expansion
    val room = ReadRoom(parts.state, page, expansion, parts, quick.look, act)
    LoadFiles(room)
    PanelScrim(expansion)
    Box(
        Modifier.onSizeChanged { size ->
            // A panel pulled open grows over the page.
            if (expansion.expanded) return@onSizeChanged
            header.bottom.floatValue = size.height.toFloat()
            // The text keeps its place while the header shrinks over it, and follows every other change,
            // such as a subject that unfolds or a turn to a mail whose pills need fewer lines.
            val height = with(density) { size.height.toDp() }
            header.resting = if (collapse() == 0f) height else maxOf(header.resting, height)
        },
    ) {
        ReadHeader(
            if (parts.row.shipmentPages.isEmpty()) parts.row.subject else page.subject,
            page,
            text.date,
            LocalDateFormatter.current.fullLabel(page.received),
            headerActions(room, text.menu),
            PanelMotion(collapse, expansion, keepsAction = true) {
                ReadExpandedContent(room) { quick.height.value = it }
            },
        )
    }
}

/**
 * How tall the Read view's panel grows for every detail: the window below the header, less the
 * bar's [padding] and a gap.
 */
@Composable
internal fun readDetailsHeight(
    header: Dp,
    padding: PaddingValues,
): Dp = grownPanelHeight(above = header, below = padding.barReach() + PageTokens.pageInset)

/** Loads the thumbnails of the page's files and which of them are kept offline, for its line and the panel. */
@Composable
private fun LoadFiles(room: ReadRoom) {
    val page = room.page
    val files =
        room.parts
            .content(page)
            ?.attachments
            ?.takeIf { it.isNotEmpty() } ?: return
    LaunchedEffect(page.id, files) { room.state.thumbnails.load(page, files) { room.act.thumbnail(page, it) } }
    LaunchedEffect(page.id, files) { room.act.loadKept(page, files) }
}

private fun headerActions(
    room: ReadRoom,
    menu: List<OptionsItem>,
): ReadHeaderActions {
    val parts = room.parts
    val actions = parts.actions
    val expansion = room.expansion
    val toggle = { if (expansion.expanded) expansion.collapse() else expansion.expandTo(GROWN_EXPANDED_STOP) }
    return ReadHeaderActions(
        onBack = parts::close,
        senderOpen = expansion.expanded,
        onDetails = toggle,
        // A change that takes the message off this list closes the page first, as filing does.
        readLater =
            actions?.readLater(parts.row)?.let { change ->
                if (change.leaves) {
                    ReadLaterChange(change.saves, leaves = true) {
                        parts.close()
                        change.apply()
                    }
                } else {
                    change
                }
            },
        menu = menu,
    )
}
