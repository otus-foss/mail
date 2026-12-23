package com.otusfoss.mail.core.newsletters.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.controls.components.ButtonPair
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetBodyInset
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.core.newsletters.presentation.UnsubscribeFlow

/** Asks whether to open the unsubscribe page that [flow] left waiting, if any. */
@Composable
internal fun UnsubscribeWebPrompt(
    flow: UnsubscribeFlow,
    openLink: (String) -> Unit,
) {
    val url = flow.webPage ?: return
    UnsubscribeWebSheet(onOpen = { openLink(url) }, onDismiss = { flow.webPage = null })
}

/**
 * Asks before opening a list's unsubscribe page in the browser, after the request the app sent
 * did not go through. The page sees the device, so the app never opens it on its own.
 */
@Composable
private fun UnsubscribeWebSheet(
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    SheetFrame("Finish on the sender's site?", onDismiss, done = null) {
        Column(Modifier.sheetBodyInset(), verticalArrangement = Arrangement.spacedBy(SheetTokens.gap)) {
            Text("The request didn't go through. The site will see your visit.", color = OtusColors.text2)
            ButtonPair(
                UiAction("Cancel", onClick = onDismiss),
                UiAction("Open site", onClick = {
                    onDismiss()
                    onOpen()
                }),
            )
        }
    }
}
