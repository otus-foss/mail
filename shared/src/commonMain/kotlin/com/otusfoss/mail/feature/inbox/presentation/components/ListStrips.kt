package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.Banner
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.rows.InboxTokens
import com.otusfoss.mail.core.messages.presentation.ListStrip

/** One of the list's strips, scrolling with the rows. */
@Composable
internal fun ListStripBanner(
    strip: ListStrip,
    modifier: Modifier = Modifier,
) {
    Banner(
        strip.icon,
        strip.text,
        listOf(UiAction(strip.actionLabel, onClick = strip.action)),
        modifier.padding(start = PageTokens.floatInset, end = PageTokens.floatInset, bottom = InboxTokens.stripGap),
    )
}
