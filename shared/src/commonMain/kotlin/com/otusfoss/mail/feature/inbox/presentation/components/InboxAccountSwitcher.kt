package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.otusfoss.core.designsystem.shared.actionbar.components.barReach
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetInset
import com.otusfoss.core.designsystem.shared.pages.elements.hiddenWhen
import com.otusfoss.core.designsystem.shared.panels.components.AccountStack
import com.otusfoss.core.designsystem.shared.panels.components.PanelSheet
import com.otusfoss.core.designsystem.shared.panels.components.PanelSheetHeader
import com.otusfoss.core.designsystem.shared.panels.elements.PanelNavigation
import com.otusfoss.core.designsystem.shared.panels.elements.PanelTitle
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing
import com.otusfoss.core.designsystem.theme.tokens.layout.PanelTokens
import com.otusfoss.core.designsystem.theme.tokens.selection.FilterTokens
import com.otusfoss.core.designsystem.theme.typography.TypeScale
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.messages.presentation.components.MailScopeChoices
import com.otusfoss.mail.core.messages.presentation.components.MailScopeSwitch
import com.otusfoss.mail.core.messages.presentation.label
import com.otusfoss.mail.core.settings.presentation.label
import com.otusfoss.mail.feature.inbox.presentation.InboxContext

/**
 * [content], the inbox's list and control panel, with [page]'s account switcher over them and above the
 * bar that [barPadding] leaves room for. [content] puts the modifier it gets on the control panel, since the
 * switcher unfolds from its height. While the switcher is open, accessibility services skip [content].
 */
@Composable
internal fun UnderAccountSwitcher(
    page: InboxContext,
    overlays: InboxOverlays,
    barPadding: PaddingValues,
    content: @Composable (panelSize: Modifier) -> Unit,
) {
    var panelHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    Box(Modifier.hiddenWhen(overlays.coverList())) {
        content(Modifier.onSizeChanged { panelHeight = with(density) { it.height.toDp() } })
    }
    page.scope?.let {
        InboxAccountSwitcher(it, page.title, overlays.accountsOpen, panelHeight, barPadding.barReach()) {
            overlays.accountsOpen = false
        }
    }
}

/**
 * The account switcher, unfolded from the inbox's control panel [collapsedHeight] tall to no further than
 * the page's bar, [barHeight] from the bottom, which stays bright and usable. It holds All mail,
 * the pinned addresses, and each account with its addresses. A choice applies at once; All mail
 * or an address also closes the panel, while an account keeps it open, since its row also opens
 * its addresses. Back, the chevron, the stack, a tap outside, or a swipe up closes it.
 */
@Composable
private fun InboxAccountSwitcher(
    scope: MailScopeSwitch,
    pageTitle: String,
    open: Boolean,
    collapsedHeight: Dp,
    barHeight: Dp,
    onDismiss: () -> Unit,
) {
    val header = scope.header
    PanelSheet(
        open,
        collapsedHeight,
        onDismiss,
        header = {
            PanelSheetHeader(
                navigation = { PanelNavigation("Close account switcher", onDismiss) },
                modifier = Modifier.semantics { paneTitle = "Show mail from" },
                actions = { AccountStack(header.avatars, "Close account switcher", onDismiss) },
            ) {
                Column(Modifier.padding(start = PanelTokens.titleStart)) {
                    PanelTitle(pageTitle)
                    Text(header.title, color = OtusColors.text2, fontSize = TypeScale.label)
                }
            }
        },
        Modifier.padding(bottom = barHeight.coerceAtLeast(FilterTokens.screenInset)),
    ) {
        Column(
            Modifier
                .weight(
                    1f,
                    fill = false,
                ).verticalScroll(rememberScrollState())
                .sheetInset(),
            verticalArrangement = Arrangement.spacedBy(Spacing.iconGap),
        ) { MailScopeChoices(scope.closingOnPick(onDismiss)) }
    }
}

/** This switch, closing the switcher through [onDismiss] once a choice that is no account is made. */
private fun MailScopeSwitch.closingOnPick(onDismiss: () -> Unit): MailScopeSwitch =
    MailScopeSwitch(accounts, chosen, pins, count, { choice ->
        onChoose(choice)
        if (choice !is MailScopeChoice.Account) onDismiss()
    }, onTogglePin)
