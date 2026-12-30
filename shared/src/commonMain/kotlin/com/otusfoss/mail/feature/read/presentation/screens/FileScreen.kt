package com.otusfoss.mail.feature.read.presentation.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.otusfoss.core.designsystem.mail.attachments.components.ZoomablePages
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_arrow_outward
import com.otusfoss.core.designsystem.resources.symbol_download
import com.otusfoss.core.designsystem.resources.symbol_draft
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBar
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBarHost
import com.otusfoss.core.designsystem.shared.actionbar.components.BarAction
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.EmptyState
import com.otusfoss.core.designsystem.shared.pages.components.belowControlPanel
import com.otusfoss.core.designsystem.shared.pages.elements.PageSurface
import com.otusfoss.core.designsystem.shared.panels.components.ChipPlacement
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanel
import com.otusfoss.core.designsystem.shared.panels.elements.PanelNavigation
import com.otusfoss.core.designsystem.shared.panels.elements.PanelTitle
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.layout.PanelTokens
import com.otusfoss.mail.feature.read.presentation.PagedFiles
import com.otusfoss.mail.feature.read.presentation.ViewedFile
import com.otusfoss.mail.feature.read.presentation.components.FileDocument
import com.otusfoss.mail.feature.read.presentation.components.kind
import com.otusfoss.mail.feature.read.presentation.components.rememberFileDocument

/**
 * A PDF or image of a mail, over the mail: its name beside Back, its pages, and a bar that opens it
 * in another app or downloads it. The system's back runs [onBack] while the viewer [isShown], and
 * no longer once it slides out.
 */
@Composable
internal fun FileScreen(
    viewed: ViewedFile,
    pagedFiles: PagedFiles?,
    isShown: Boolean,
    onBack: () -> Unit,
    onOpenInApp: () -> Unit,
    onDownload: () -> Unit,
) {
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = isShown,
        onBackCompleted = onBack,
    )
    val document = rememberFileDocument(viewed, pagedFiles)
    var panelHeight by remember { mutableIntStateOf(0) }
    PageSurface {
        ActionBarHost(
            bar = { FileBar(onOpenInApp, onDownload) },
            Modifier.belowControlPanel().keepSidewaysDrags(),
        ) { barPadding ->
            Box(Modifier.fillMaxSize()) {
                // The pages wait for the panel's height, so they never start under it and then move.
                if (panelHeight > 0) {
                    val top = with(LocalDensity.current) { panelHeight.toDp() }
                    val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal).asPaddingValues()
                    val bottom = barPadding.calculateBottomPadding()
                    // The zoom is saved under the keys above it: this one for the file, FileBody's for the kind.
                    // Both have the same value after a recreated screen, and another file gets another.
                    key(viewed.stored.path) {
                        FileBody(document, sides + PaddingValues(top = top, bottom = bottom))
                    }
                }
                ContextPanel(
                    Modifier.onSizeChanged { panelHeight = it.height },
                    placement = ChipPlacement.None,
                    navigation = { PanelNavigation("Back", onBack) },
                ) { PanelTitle(viewed.file.name, Modifier.padding(start = PanelTokens.titleStart)) }
            }
        }
    }
}

/** The file's pages, or what stands in their place, clear of what [padding] says floats over them. */
@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun FileBody(
    document: FileDocument,
    padding: PaddingValues,
) {
    updateTransition(document, label = "File").Crossfade(
        Modifier.fillMaxSize(),
        motionTween(),
        contentKey = { it.kind },
    ) { shown ->
        when (shown) {
            FileDocument.Opening -> {
                Box(Modifier.fillMaxSize())
            }

            is FileDocument.Shown -> {
                ZoomablePages(shown.pages, Modifier.fillMaxSize(), contentPadding = padding)
            }

            FileDocument.Unreadable -> {
                Box(Modifier.fillMaxSize().padding(padding)) {
                    EmptyState("Can't show this file", description = null, icon = Res.drawable.symbol_draft)
                }
            }
        }
    }
}

@Composable
private fun FileBar(
    onOpenInApp: () -> Unit,
    onDownload: () -> Unit,
) {
    ActionBar(
        BarAction(UiAction("Open in app", Res.drawable.symbol_arrow_outward, onClick = onOpenInApp)),
        secondary = listOf(BarAction(UiAction("Download", Res.drawable.symbol_download, onClick = onDownload))),
    )
}

/** Takes sideways drags, so one over the viewer never pulls out the sidebar. */
private fun Modifier.keepSidewaysDrags(): Modifier =
    pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> change.consume() } }
