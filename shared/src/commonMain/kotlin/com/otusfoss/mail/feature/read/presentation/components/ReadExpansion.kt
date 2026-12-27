package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.otusfoss.core.designsystem.mail.attachments.components.AttachmentActions
import com.otusfoss.core.designsystem.mail.attachments.components.AttachmentFile
import com.otusfoss.core.designsystem.mail.attachments.components.AttachmentList
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_code
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetInset
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.panels.components.GrownPanelLayers
import com.otusfoss.core.designsystem.shared.panels.components.PanelExpansion
import com.otusfoss.core.designsystem.shared.panels.components.grownStopHeight
import com.otusfoss.core.designsystem.shared.panels.components.quickViewHeight
import com.otusfoss.core.designsystem.shared.panels.components.rememberLastStopShows
import com.otusfoss.core.designsystem.shared.panels.components.rememberPanelExpansion
import com.otusfoss.core.designsystem.shared.settings.components.SettingPageRow
import com.otusfoss.core.designsystem.theme.tokens.layout.QuickViewTokens
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.presentation.actions.offerMove
import com.otusfoss.mail.core.messages.presentation.actions.waitsInScheduled
import com.otusfoss.mail.core.messages.presentation.attachmentSummary
import com.otusfoss.mail.core.messages.presentation.fullLabel
import com.otusfoss.mail.feature.read.presentation.ReadSheet
import com.otusfoss.mail.feature.read.presentation.ReadState

/**
 * How far the Read view's control panel is dragged open: regular, its usual height; expanded, the
 * message's details, [quick] tall once measured; and full, everything about the message, [details]
 * tall. Back steps down to regular.
 */
@Composable
internal fun rememberReadExpansion(
    quick: Dp?,
    details: Dp,
): PanelExpansion {
    // The expanded stop stays a row shorter than the full one, so long details never swap them.
    val expanded = quick?.let(::grownStopHeight)?.coerceAtMost(details - QuickViewTokens.jumpHeight)
    val expansion = rememberPanelExpansion(listOf(expanded ?: quickViewHeight(), details))
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = expansion.expanded,
        onBackCompleted = expansion::collapse,
    )
    return expansion
}

/**
 * What the Read view's grown panel reads and does: the conversation in [state] and the [page] on
 * screen, whose files [act] opens and saves. [open] shows one of the view's sheets, bringing the
 * panel back first.
 */
internal class ReadRoom(
    val state: ReadState,
    val page: MailMessage,
    val expansion: PanelExpansion,
    val parts: ReadParts,
    val look: ReadPageLook,
    val act: ReadLineActions,
) {
    fun open(sheet: ReadSheet) {
        expansion.collapse()
        state.sheet = sheet
    }

    /**
     * What a tap in the details does. Scheduled mail stays where it waits, so its folders take no tap.
     * Where the server allows one folder per mail, a tap on the folder moves the mail instead of
     * adding folders.
     */
    fun detailActions(): DetailActions {
        val showPerson = { person: MailSender -> state.sheet = ReadSheet.Person(person) }
        val onPerson = showPerson.takeIf { parts.read.services.person != null }
        val folders = { state.sheet = ReadSheet.Folders }
        return when {
            parts.row.waitsInScheduled -> DetailActions(onFolders = null, onAdd = null, onPerson)
            parts.read.folders.oneEach(page) -> DetailActions(move(), onAdd = null, onPerson)
            else -> DetailActions(folders, onAdd = folders, onPerson)
        }
    }

    /** Move as the menu offers it, for the whole conversation; null where it has nowhere to go. */
    private fun move(): (() -> Unit)? =
        parts.actions
            ?.offerMove(listOf(parts.row), parts.moveChoice::choose)
            ?.let { offered -> { parts.perform(offered) } }

    /** The page's files as the panel shows them; null until its body loads and when it has none. */
    fun files(): PanelFiles? {
        val files = parts.content(page)?.attachments?.takeIf { it.isNotEmpty() } ?: return null
        return PanelFiles(
            files.map { it.shown(act.isKept(page, it), state.thumbnails.of(page, it)) },
            attachmentSummary(files),
            act.files(page, files),
        )
    }
}

/** A page's files as [shown] in the panel, their [summary] line, and what a tap on one does. */
internal class PanelFiles(
    val shown: List<AttachmentFile>,
    val summary: String,
    val actions: AttachmentActions,
)

/**
 * The Read view's grown room: the message's details at both stops, which stay still between them, and
 * under them, toward the full stop, how it was delivered, every file, more mail from its sender, and
 * its source, which fade with how far the panel is open.
 */
@Composable
internal fun ReadExpandedContent(
    room: ReadRoom,
    onQuickHeight: (Dp) -> Unit,
) {
    val density = LocalDensity.current
    GrownPanelLayers(
        room.expansion,
        lastStopOpen = rememberLastStopShows(room.expansion),
        quick = {},
        lastStop = { ReadDetails(room) },
        shared = {
            // Measured at its full height, also while the panel is still opening toward it.
            MessageRecord(
                room.page,
                LocalDateFormatter.current.fullLabel(room.page.received),
                room.look.foldersOf(room.page),
                room.detailActions(),
                Modifier
                    .wrapContentHeight(Alignment.Top, unbounded = true)
                    .onSizeChanged { onQuickHeight(with(density) { it.height.toDp() }) }
                    .sheetInset(),
            )
        },
    )
}

/**
 * What the full stop adds under the details: how the message was delivered, its files as a list,
 * more mail from its sender, and its original source.
 */
@Composable
private fun ReadDetails(room: ReadRoom) {
    val delivered =
        room.parts
            .content(room.page)
            ?.unsubscribe
            ?.deliveredTo
            .orEmpty()
    Column(Modifier.fillMaxWidth()) {
        DeliveryRecord(room.page, delivered, Modifier.sheetInset())
        room.files()?.let { AttachmentList(it.shown, it.summary, it.actions) }
        Box(Modifier.sheetInset()) { ReadMoreMail(room) }
        // The row insets its own text, so it takes the smaller inset to line up with the rows above.
        SettingPageRow(
            "Show original",
            { room.open(ReadSheet.Details(room.page)) },
            Modifier.sheetRowInset(),
            icon = Res.drawable.symbol_code,
        )
    }
}
