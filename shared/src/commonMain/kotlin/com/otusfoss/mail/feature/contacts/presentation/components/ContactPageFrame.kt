package com.otusfoss.mail.feature.contacts.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBarHost
import com.otusfoss.core.designsystem.shared.pages.components.belowControlPanel
import com.otusfoss.core.designsystem.shared.pages.components.pageSideInset
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle

/**
 * A contact page: its [panel] over the [body], with the action [bar] below, or no bar while it is
 * null, such as while the editor's keyboard is up. The body gets the modifier that gives it the
 * rest of the page, insets it from the sides, and scrolls it clear of the bar.
 */
@Composable
internal fun ContactPageFrame(
    bar: (@Composable () -> Unit)?,
    panel: @Composable () -> Unit,
    body: @Composable (Modifier) -> Unit,
) {
    ProvideTextStyle(panelTextStyle()) {
        ActionBarHost(bar, Modifier.fillMaxSize().belowControlPanel()) { barPadding ->
            Column(Modifier.fillMaxSize()) {
                panel()
                body(
                    Modifier
                        .weight(1f)
                        .pageSideInset()
                        .verticalScroll(rememberScrollState())
                        .padding(barPadding)
                        .padding(vertical = PageTokens.contentInset),
                )
            }
        }
    }
}
