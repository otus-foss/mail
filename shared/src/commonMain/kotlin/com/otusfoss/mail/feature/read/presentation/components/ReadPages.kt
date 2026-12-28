package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import com.otusfoss.core.designsystem.shared.pages.elements.turnDim
import com.otusfoss.core.designsystem.shared.pages.elements.turnSeam
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.ReadState
import kotlinx.coroutines.flow.Flow

/**
 * The conversation's pages side by side, newest first and leftmost; swiping left goes back in
 * time. Each page loads its body with [loadContent] as it or its neighbor shows, so swiping is
 * instant. Its [lines] show above its text. The sender details show on the page on screen while
 * [ReadState.details] is on; the pill of a quoted person they list opens them. While a drag of
 * [swipes] heads to another page, the page
 * that letting go lands on is the bright one, and a line marks the edge between the two.
 */
@Composable
internal fun ReadPages(
    swipes: ReadSwipes,
    lines: PageLines,
    loadContent: (MailMessage) -> Flow<MessageContent?>,
    onDetails: () -> Unit,
    modifier: Modifier = Modifier,
    insets: PaddingValues = PaddingValues(),
) {
    val state = lines.state
    // The pager's own drag is off: [ReadSwipes.pages] in [modifier] turns the pages, more strictly.
    HorizontalPager(
        swipes.pager,
        modifier,
        beyondViewportPageCount = 1,
        userScrollEnabled = false,
        key = { state.pages.getOrNull(it)?.id ?: it },
    ) { index ->
        val page = state.pages.getOrNull(index) ?: return@HorizontalPager
        LaunchedEffect(page.id) { state.bodies.load(page, loadContent) }
        val body = state.bodies.body(page)
        // The preview shown while the body loads is too short to hold a restored position.
        LaunchedEffect(page.id, body is PageBody.Loaded) { if (body is PageBody.Loaded) state.resumeScroll(page) }
        val showPerson = { address: String -> onDetails.takeIf { page.shows(address) } }
        val look = lines.look
        val quotes = PageQuotes(look.hidesQuote(index), showPerson)
        val turning = Modifier.fillMaxSize().turnSeam(index, swipes.turn).turnDim(index, swipes.turn)
        val relayImages = look.relayImages(page, body, quotes.hide)
        ReadPageBody(
            page,
            body,
            look.images(page, body, relayImages),
            look.links,
            turning,
            state.scroll(page),
            quotes,
            insets,
            lines.room(page, (body as? PageBody.Loaded)?.content, LocalDensity.current.fontScale),
        ) { ReadLines(lines, index, body, relayImages) }
    }
}

/** Whether the sender details of this message show [address], as its sender or a recipient. */
private fun MailMessage.shows(address: String): Boolean =
    (listOf(sender) + to + cc).any { it.address.equals(address, ignoreCase = true) }
