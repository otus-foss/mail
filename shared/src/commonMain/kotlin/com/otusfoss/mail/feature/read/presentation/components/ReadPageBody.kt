package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextDirection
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
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageHtml
import com.otusfoss.mail.core.messages.domain.quotes.QuoteLevelText
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import com.otusfoss.mail.core.settings.domain.PhraseHighlights
import com.otusfoss.mail.core.text.presentation.components.LinkedText
import com.otusfoss.mail.core.text.presentation.components.TextCorrection
import com.otusfoss.mail.feature.read.domain.HighlightRange
import com.otusfoss.mail.feature.read.domain.LinkCheck
import com.otusfoss.mail.feature.read.presentation.HighlightRequest
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.PageScroll
import com.otusfoss.mail.feature.read.presentation.PlainPage
import com.otusfoss.mail.feature.read.presentation.plainPage
import kotlinx.coroutines.withContext

/**
 * One page of the Read view: the [message]'s text, which scrolls as [scroll] says behind whatever floats
 * over the page's edges. [insets] leaves room at its top and bottom so it can scroll clear of them. Its
 * quoted part folds under it as [quotes] says, and levels quoted inside it fold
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
    changes: ChangedDetails? = null,
    highlights: PhraseHighlights = PhraseHighlights.Off,
) {
    val top = insets.calculateTopPadding() + ReadTokens.textTop
    val room =
        PageRoom(
            PaddingValues(start = textSide, top = top, end = textSide, bottom = insets.calculateBottomPadding()),
            maxTop = top + headerGrowth * LocalDensity.current.fontScale.coerceAtLeast(1f),
        )
    Box(modifier) {
        MessageText(message, body, images, links, quotes, room, scroll, changes = changes, highlights = highlights)
    }
}

/**
 * The room around a page's text. Its top can grow up to [maxTop], such as when a long subject unfolds in
 * the header; an HTML page loads again for more.
 */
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
    changes: ChangedDetails? = null,
    highlights: PhraseHighlights = PhraseHighlights.Off,
) {
    val content = (body as? PageBody.Loaded)?.content
    val html = content?.html
    val request = HighlightRequest.forPage(message, content, highlights, preview, quotes.hide)
    SideEffect { scroll.showsHtml = html != null }
    if (html != null) {
        // Designed HTML runs edge to edge; HtmlView keeps only HTML without a layout off the sides.
        HtmlBody(
            html,
            images,
            rememberPageLinks(message.sender, links),
            quotes.hide,
            room,
            scroll.html,
            preview,
            request,
        )
    } else {
        val text = content?.text?.ifBlank { null } ?: message.preview.ifBlank { message.body }
        val note =
            when {
                body is PageBody.Failed -> "Couldn't load the full message."
                content?.truncated == true -> "Only the start of this message was loaded."
                else -> null
            }
        PlainBody(text, note, quotes, room.insets, scroll.list, preview, changes, request)
    }
}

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
    preview: Boolean,
    request: HighlightRequest?,
) {
    val quick = remember(html.html) { html.html.takeIf { it.length <= QUICK_FOLD_CHARS }?.let(::htmlFold) }
    val slow by produceState<Pair<String, HtmlFold>?>(null, html.html) {
        if (quick == null) {
            value = html.html to withContext(CpuScheduler.shared.on(WorkPriority.Immediate)) { htmlFold(html.html) }
        }
    }
    val shown = quick ?: slow?.takeIf { it.first == html.html }?.second ?: return
    // On the relay route the page waits for its images' states, so it does not load twice.
    if (images.waiting) return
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
    changes: ChangedDetails?,
    request: HighlightRequest?,
) {
    val quick = remember(text) { text.takeIf { it.length <= QUICK_FOLD_CHARS }?.let(::plainPage) }
    val slow by produceState<Pair<String, PlainPage>?>(null, text) {
        if (quick == null) {
            value = text to withContext(CpuScheduler.shared.on(WorkPriority.Immediate)) { plainPage(text) }
        }
    }
    val page = quick ?: slow?.takeIf { it.first == text }?.second ?: return
    val marks = rememberHighlights(request, page)
    val starts =
        remember(page, changes) {
            changes?.let { page.chunks.runningFold(0) { start, chunk -> start + chunk.length + 1 } }
        }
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
                // An item, not padding, so the header knows how far the text scrolled under it.
                item { Spacer(Modifier.height(room.calculateTopPadding())) }
                itemsIndexed(page.chunks) { index, chunk ->
                    val start = starts?.get(index) ?: 0
                    val corrections =
                        remember(changes, start, chunk) {
                            changes?.inChunk(start, chunk).orEmpty()
                        }
                    PlainText(chunk, corrections, marks?.getOrNull(index))
                }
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

/**
 * A piece of the text, with its links. Each paragraph takes the direction of its first letter, so
 * Arabic or Hebrew reads right to left; the full width lets it start at the right edge.
 */
@Composable
private fun PlainText(
    text: String,
    corrections: List<TextCorrection>,
    marks: List<HighlightRange>?,
) {
    val layout = if (marks == null) null else remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    val visible =
        marks?.filterNot { mark ->
            corrections.any { it.range.first < mark.endExclusive && it.range.last >= mark.start }
        }
    LinkedText(
        text,
        Modifier.fillMaxWidth().phraseBackground(text, visible, layout),
        LocalTextStyle.current.copy(lineHeight = ReadTokens.textLineHeight, textDirection = TextDirection.Content),
        corrections,
        onTextLayout = { layout?.value = it },
    )
}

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

/** How much taller the header can get over an open page: a long subject and its pills, on lines of their own. */
private val headerGrowth = 240.dp

/** A body up to this many characters splits on the main thread, too quickly to show a blank page. */
private const val QUICK_FOLD_CHARS = 16_000
