package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.pages.elements.turnDim
import com.otusfoss.core.designsystem.shared.pages.elements.turnSeam
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.settings.domain.PhraseHighlights
import kotlinx.coroutines.flow.Flow

/**
 * The conversation's pages side by side, newest first and leftmost; swiping left goes back in
 * time. Each page loads its body with [loadContent], and what the card above the bar says about it, as
 * it or its neighbor shows, so swiping is instant. The pill of a quoted person whom the sender details
 * list opens them. While a drag of [swipes] heads to another page, the page that letting go lands on is
 * the bright one, and a line marks the edge between the two. [insets] says how much of each page
 * something floats over.
 */
@Composable
internal fun ReadPages(
    swipes: ReadSwipes,
    lines: PageLines,
    loadContent: (MailMessage) -> Flow<MessageContent?>,
    onDetails: () -> Unit,
    modifier: Modifier = Modifier,
    insets: (MailMessage) -> PaddingValues,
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
        val showPerson = { address: String -> onDetails.takeIf { page.shows(address) } }
        val look = lines.look
        val quotes = PageQuotes(look.hidesQuote(index), showPerson)
        val turning = Modifier.fillMaxSize().turnSeam(index, swipes.turn).turnDim(index, swipes.turn)
        val relayImages = look.relayImages(page, body, quotes.hide)
        LookUpPage(lines, page, body, relayImages)
        ReadPageBody(
            page,
            body,
            look.images(page, body, relayImages),
            look.links,
            turning,
            state.scroll(page),
            quotes,
            insets(page),
            changes = lines.changedDetails(page, body),
            highlights = if (index == swipes.pager.currentPage) look.highlights() else PhraseHighlights.Off,
        )
    }
}

/** Whether the sender details of this message show [address], as its sender or a recipient. */
private fun MailMessage.shows(address: String): Boolean =
    (listOf(sender) + to + cc).any { it.address.equals(address, ignoreCase = true) }
