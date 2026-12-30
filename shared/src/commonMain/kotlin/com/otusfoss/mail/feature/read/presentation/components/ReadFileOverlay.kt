package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.pages.components.LocalBottomClearance
import com.otusfoss.core.designsystem.shared.pages.components.SlidingOverlay
import com.otusfoss.core.designsystem.shared.pages.components.ignoreSecondTap
import com.otusfoss.core.designsystem.shared.pages.elements.hiddenWhen
import com.otusfoss.mail.feature.read.presentation.pageOf
import com.otusfoss.mail.feature.read.presentation.screens.FileScreen

/**
 * The mail's [page] with the file viewer over it while a file is viewed. The viewer slides in over
 * the mail, which stays where it was and is hidden from screen readers. Its bar opens and saves the
 * file through [act].
 */
@Composable
internal fun ReadFileOverlay(
    parts: ReadParts,
    act: ReadLineActions,
    page: @Composable () -> Unit,
) {
    val state = parts.state
    val viewing = state.viewed != null
    SlidingOverlay(
        state.viewed,
        // A double tap on the viewer's Back would otherwise press the mail's Back under it.
        Modifier.ignoreSecondTap(viewing),
        base = { CoveredPage(viewing, page) },
    ) { viewed ->
        FileScreen(
            viewed,
            parts.read.services.files.paged,
            isShown = viewing,
            onBack = { state.viewed = null },
            onOpenInApp = { act.transfers.openInApp(viewed.file, viewed.stored) },
            onDownload = { act.transfers.save(state.pageOf(viewed, parts.row), listOf(viewed.file)) },
        )
    }
}

/** The mail under the viewer. While [covered], screen readers skip it and toasts no longer stand on its card. */
@Composable
private fun CoveredPage(
    covered: Boolean,
    page: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalBottomClearance provides LocalBottomClearance.current.takeUnless { covered }) {
        Box(Modifier.hiddenWhen(covered), propagateMinConstraints = true) { page() }
    }
}
