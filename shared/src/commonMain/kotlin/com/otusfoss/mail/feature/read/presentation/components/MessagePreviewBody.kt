package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.rows.EntryTokens
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.withContent
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ReadState

/**
 * The body of [row]'s newest mail for a look at it over the list, drawn and kept private as the
 * open mail does, but as tall as its content and marking nothing read. The row's own text shows
 * until the body has loaded and drawn. [onLoaded] gets the mail with its full text.
 */
@Composable
fun MessagePreviewBody(
    row: MailMessage,
    read: ReadContext,
    onLoaded: (MailMessage) -> Unit,
) {
    val state = remember(row.id) { ReadState(row) }
    val page = state.pages.first()
    val body = state.bodies.body(page)
    val currentOnLoaded by rememberUpdatedState(onLoaded)
    LaunchedEffect(page.id) { state.bodies.load(page, read.loads.content) }
    LaunchedEffect(body) { if (body is PageBody.Loaded) currentOnLoaded(page.withContent(body.content)) }
    val look = rememberPageLook(read, state, row)
    val hideQuote = look.hidesQuote(0)
    val images = look.images(page, body, look.relayImages(page, body, hideQuote))
    val quotes = PageQuotes(hide = hideQuote)
    if ((body as? PageBody.Loaded)?.content?.html == null) {
        MessageText(page, body, images, look.links, quotes, room, preview = true)
        return
    }
    var drawn by remember(page.id) { mutableStateOf(false) }
    val shown by animateFloatAsState(if (drawn) 1f else 0f, motionTween())
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.onSizeChanged { if (it.height > 0) drawn = true }.graphicsLayer { alpha = shown }) {
            MessageText(page, body, images, look.links, quotes, room, preview = true)
        }
        if (shown < 1f) {
            Box(Modifier.graphicsLayer { alpha = 1f - shown }) {
                MessageText(page, PageBody.Loading, images, look.links, quotes, room, preview = true)
            }
        }
    }
}

/** In line with the header of the preview's card, a little below it, and clear of the fade over its bottom edge. */
private val room =
    PageRoom(
        PaddingValues(
            start = EntryTokens.paddingHorizontal,
            top = PageTokens.pageInset,
            end = EntryTokens.paddingHorizontal,
            bottom = PageTokens.pageInset,
        ),
    )
