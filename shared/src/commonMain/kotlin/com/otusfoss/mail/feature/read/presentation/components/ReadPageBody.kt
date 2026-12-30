package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.otusfoss.core.designsystem.mail.read.components.QuoteFold
import com.otusfoss.core.designsystem.mail.read.components.QuotedLevel
import com.otusfoss.core.designsystem.mail.read.elements.HtmlScroll
import com.otusfoss.core.designsystem.mail.read.elements.HtmlView
import com.otusfoss.core.designsystem.shared.people.components.NamedAvatar
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.content.ReadTokens
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.typography.TypeScale
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageHtml
import com.otusfoss.mail.core.messages.domain.quotes.QuoteLevelText
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import com.otusfoss.mail.core.settings.domain.PhraseHighlights
import com.otusfoss.mail.feature.read.domain.LinkCheck
import com.otusfoss.mail.feature.read.presentation.HighlightRequest
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.PageScroll
import com.otusfoss.mail.feature.read.presentation.PlainPage
import com.otusfoss.mail.feature.read.presentation.plainPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * One page of the Read view: its [lines], which end with their space to the text, then the [message]'s
 * text. They scroll as one, as [scroll] says, behind whatever floats over the page's edges. [insets]
 * leaves room at its top and bottom so it can scroll clear of them, and the lines never take more
 * than [linesRoom]. Its quoted part folds under it as [quotes] says, and levels quoted inside it fold
 * to a row each. [links] checks where its links go. While the [body] loads, the preview shows; when
 * it failed, the preview stays with a note.
 */
@Composable
internal fun ReadPageBody(
    message: MailMessage,
    body: PageBody,
    images: PageImages,
    links: LinkCheck,
    modifier: Modifier = Modifier,
    scroll: PageScroll = remember { PageScroll() },
    quotes: PageQuotes = PageQuotes(),
    insets: PaddingValues = PaddingValues(),
    linesRoom: Dp = 0.dp,
    highlights: PhraseHighlights = PhraseHighlights.Off,
    lines: @Composable ColumnScope.() -> Unit = {},
) {
    // The lines are measured first, so the text gets its room before it first draws.
    SubcomposeLayout(modifier) { constraints ->
        val insetTop = insets.calculateTopPadding()
        val tops =
            subcompose(LINES) {
                Column(
                    // A drag on the lines scrolls the page they belong to.
                    Modifier.scrollable(scroll.target, Orientation.Vertical, reverseDirection = true),
                    content = lines,
                )
            }.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity)) }
        val height = (tops.maxOfOrNull { it.height } ?: 0).toDp()
        val room =
            PageRoom(
                PaddingValues(
                    start = textSide,
                    end = textSide,
                    top = insetTop + height,
                    bottom = insets.calculateBottomPadding(),
                ),
                insetTop + linesRoom,
            )
        val bodies =
            subcompose(
                BODY,
            ) { MessageText(message, body, images, links, quotes, room, scroll, highlights = highlights) }
                .map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            bodies.forEach { it.place(0, 0) }
            val above = scroll.point.aboveText ?: return@layout
            tops.forEach { it.place(0, insetTop.roundToPx() - above.roundToInt()) }
        }
    }
}

/** The room around a page's text, whose top grows to at most [maxTop] as the lines above it open. */
internal class PageRoom(
    val insets: PaddingValues,
    val maxTop: Dp = 0.dp,
)

/**
 * The message's HTML, or else its text, with [room] around it to scroll clear of what floats over
 * it, and tells [scroll] where it is. It fills its page, or in a [preview] is as tall as its content,
 * up to the height it may take.
 */
@Composable
internal fun MessageText(
    message: MailMessage,
    body: PageBody,
    images: PageImages,
    links: LinkCheck,
    quotes: PageQuotes,
    room: PageRoom,
    scroll: PageScroll = remember { PageScroll() },
    preview: Boolean = false,
    highlights: PhraseHighlights = PhraseHighlights.Off,
) {
    val content = (body as? PageBody.Loaded)?.content
    val html = content?.html
    val request = HighlightRequest.forPage(message, content, highlights, preview, quotes.hide)
    SideEffect { scroll.showsHtml = html != null }
    var painted by remember(message.id) { mutableStateOf(false) }
    if (html != null) {
        // Designed HTML runs edge to edge; HtmlView keeps only HTML without a layout off the sides.
        HtmlBody(
            html,
            images,
            rememberPageLinks(message.sender, links),
            quotes.hide,
            room,
            scroll.html,
            HtmlDisplay(preview, request),
        ) {
            painted = true
        }
    }
    // The preview covers the web view until it has painted, so the text never leaves the screen.
    if (html == null || (!painted && !preview)) {
        if (html != null) Spacer(Modifier.fillMaxSize().background(OtusColors.bgRegular))
        val plain = content?.takeIf { html == null }
        val text = plain?.text?.ifBlank { null } ?: message.preview.ifBlank { message.body }
        val note =
            when {
                body is PageBody.Failed -> "Couldn't load the full message."
                plain?.truncated == true -> "Only the start of this message was loaded."
                else -> null
            }
        PlainBody(text, note, quotes, room.insets, scroll.list, preview, request.takeIf { html == null })
    }
}

private data class HtmlDisplay(
    val preview: Boolean,
    val request: HighlightRequest?,
)

/**
 * The message's HTML with its quote folded. A short message splits at once; a long one takes a
 * while, so it splits off the main thread, and the page shows once it is done. A fold made for
 * other HTML never shows.
 */
@Composable
private fun HtmlBody(
    html: MessageHtml,
    images: PageImages,
    links: PageLinks,
    hideQuote: Boolean,
    room: PageRoom,
    scroll: HtmlScroll,
    display: HtmlDisplay,
    onShown: () -> Unit = {},
) {
    val (preview, request) = display
    val quick = remember(html.html) { html.html.takeIf { it.length <= QUICK_FOLD_CHARS }?.let(::htmlFold) }
    val slow by produceState<Pair<String, HtmlFold>?>(null, html.html) {
        if (quick == null) value = html.html to withContext(Dispatchers.Default) { htmlFold(html.html) }
    }
    val shown = quick ?: slow?.takeIf { it.first == html.html }?.second
    // On the relay route the page waits for its images' states, so it does not load twice.
    if (shown == null || images.waiting) return
    val main = highlightedHtml(shown.main, html.reader, request) ?: return
    HtmlView(
        main,
        images.load,
        links::tap,
        bodySize(preview),
        onHoldLink = links::hold,
        onShowRemote = images.onPlaceholder,
        quote = shown.quote?.takeUnless { hideQuote },
        insets = room.insets,
        localImages = images.local,
        maxTop = room.maxTop,
        scroll = scroll,
        preview = preview,
        onShown = onShown,
    )
    links.Sheet()
}

/**
 * The message's text with its quote folded. As with HTML, a long text splits off the main thread
 * and the page shows once it is done; its pieces lay out only as they scroll into view. Its web and
 * mail addresses open and its text can be selected, as in HTML, but a [preview] selects none.
 */
@Composable
private fun PlainBody(
    text: String,
    note: String?,
    quotes: PageQuotes,
    room: PaddingValues,
    list: LazyListState,
    preview: Boolean,
    request: HighlightRequest?,
) {
    val quick = remember(text) { text.takeIf { it.length <= QUICK_FOLD_CHARS }?.let(::plainPage) }
    val slow by produceState<Pair<String, PlainPage>?>(null, text) {
        if (quick == null) value = text to withContext(Dispatchers.Default) { plainPage(text) }
    }
    val page = quick ?: slow?.takeIf { it.first == text }?.second ?: return
    val marks = rememberHighlights(request, page)
    var expanded by remember(text) { mutableStateOf(false) }
    val levels =
        page.quoteLevels
            .takeUnless { quotes.hide }
            .orEmpty()
            .map { it.shown(quotes.showPerson) }
    val partTop = Modifier.padding(top = ReadTokens.partGap)
    val direction = LocalLayoutDirection.current
    val body =
        @Composable {
            LazyColumn(
                bodySize(preview),
                list,
                contentPadding =
                    PaddingValues(
                        start = room.calculateStartPadding(direction),
                        end = room.calculateEndPadding(direction),
                        bottom = PageTokens.contentInset + room.calculateBottomPadding(),
                    ),
            ) {
                // An item, not padding, so the lines above the text know how far it scrolled under them.
                item { Spacer(Modifier.height(room.calculateTopPadding())) }
                itemsIndexed(page.chunks) { index, chunk -> PlainText(chunk, marks?.getOrNull(index)) }
                if (levels.isNotEmpty()) {
                    item {
                        QuoteFold(levels.first(), expanded, { expanded = !expanded }, partTop, deeper = levels.drop(1))
                    }
                }
                note?.let { item { Text(it, partTop, color = OtusColors.text2, fontSize = TypeScale.label) } }
            }
        }
    if (preview) body() else SelectionContainer { body() }
}

/** The whole page, or for a [preview] no more height than its content takes. */
private fun bodySize(preview: Boolean): Modifier = if (preview) Modifier.fillMaxWidth() else Modifier.fillMaxSize()

/** This level as the fold shows it: the person's pill, when the quote names them, runs [showPerson]. */
private fun QuoteLevelText.shown(showPerson: (address: String) -> (() -> Unit)?): QuotedLevel =
    QuotedLevel(
        header?.let { NamedAvatar(it.name, chipAvatar(null, it.name, it.address.orEmpty())) },
        header?.date.orEmpty(),
        text,
        header?.address?.let(showPerson),
        header?.fullDate.orEmpty(),
    )

private val textSide = PageTokens.pageInset + PageTokens.textInset

private const val LINES = "lines"
private const val BODY = "body"

/** A body up to this many characters splits on the main thread, too quickly to show a blank page. */
private const val QUICK_FOLD_CHARS = 16_000
