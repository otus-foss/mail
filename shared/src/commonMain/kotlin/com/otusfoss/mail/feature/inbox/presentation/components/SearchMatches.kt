package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import com.otusfoss.core.designsystem.mail.quickview.components.QuickFace
import com.otusfoss.core.designsystem.mail.quickview.components.QuickFaceLook
import com.otusfoss.core.designsystem.mail.quickview.components.ScrollingFaces
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_search
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBar
import com.otusfoss.core.designsystem.shared.actionbar.components.BarAction
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetInset
import com.otusfoss.core.designsystem.shared.pages.components.PageNote
import com.otusfoss.core.designsystem.shared.rows.components.FoldingSection
import com.otusfoss.core.designsystem.shared.rows.components.LocalEntriesOnRaised
import com.otusfoss.core.designsystem.shared.rows.components.SectionFold
import com.otusfoss.core.designsystem.shared.rows.components.entryNeighbors
import com.otusfoss.core.designsystem.shared.rows.components.rememberSectionFold
import com.otusfoss.core.designsystem.shared.rows.elements.SectionCaption
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.core.designsystem.theme.tokens.rows.EntryTokens
import com.otusfoss.core.designsystem.theme.tokens.rows.InboxTokens
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import com.otusfoss.mail.core.messages.presentation.components.firstName
import com.otusfoss.mail.core.messages.presentation.components.mailToday
import com.otusfoss.mail.feature.inbox.domain.SearchField
import com.otusfoss.mail.feature.inbox.domain.looksLikeAddress
import com.otusfoss.mail.feature.inbox.presentation.FilterCount
import com.otusfoss.mail.feature.inbox.presentation.InboxState
import com.otusfoss.mail.feature.inbox.presentation.InboxStatus
import com.otusfoss.mail.feature.inbox.presentation.conversationRow
import com.otusfoss.mail.feature.inbox.presentation.showLabel

/**
 * What a typed search finds: the people whose name or address matches in a row of faces, and every
 * hit under it as the list shows them. Scrolling the hits on folds the faces away under their
 * caption, and back at the top they unfold.
 */
@Composable
internal fun SearchMatches(
    room: SearchRoom,
    modifier: Modifier,
) {
    val state = room.state
    val sources = room.sources
    val query = state.search.query
    val hits = room.loaded.listed.matching(state.matching)
    val own = sources.page.rowLook.own
    val accounts =
        sources.page.scope
            ?.accounts
            .orEmpty()
    // The user is no one to search for, even where they sent themselves mail: neither their sending
    // identities nor any address their accounts list.
    val field = state.search.field
    val people =
        remember(hits, query, own, accounts, field) {
            // A search in the subject or body is not looking for anyone.
            if (field != SearchField.Anywhere) return@remember emptyList()
            val addresses = accounts.flatMap { it.addresses }.map { EmailAddressKey(it) }.toSet()
            matchingPeople(hits, query).filterNot {
                own.isMineAnywhere(it.address) || EmailAddressKey(it.address) in addresses
            }
        }
    val fold = rememberSectionFold()
    Column(modifier.nestedScroll(fold.connection)) {
        // Mail needs its caption only to set it apart from the people above it.
        if (people.isNotEmpty()) {
            SearchPeople(room, people, looksLikeAddress(query), fold)
            SectionCaption("Mail", Modifier.sheetInset())
        }
        SearchMail(room, hits, Modifier.weight(1f))
    }
}

/**
 * The matching [people] as faces in a row that scrolls, counting the ones still to the right.
 * Each face is named by its address while the query is one [byAddress], else by first name, and
 * shows that person's mail.
 */
@Composable
private fun SearchPeople(
    room: SearchRoom,
    people: List<MailSender>,
    byAddress: Boolean,
    fold: SectionFold,
) {
    val state = room.state
    FoldingSection("People", fold, Modifier.sheetInset()) {
        ScrollingFaces(
            people.map { person ->
                QuickFace(
                    if (byAddress) person.address else person.firstName,
                    "Mail from ${person.shownName}",
                    QuickFaceLook.Person(person.chipAvatar),
                    {
                        state.update(state.search.copy(query = "", senders = setOf(person.address)))
                        state.showResults()
                    },
                )
            },
            Modifier.padding(horizontal = InboxTokens.pageInset),
        )
    }
}

/** Every hit as the list draws it, on the page's color so the rows stand out from the raised panel. */
@Composable
private fun SearchMail(
    room: SearchRoom,
    hits: List<MailMessage>,
    modifier: Modifier,
) {
    val focus = LocalFocusManager.current
    val today = mailToday()
    val look = room.sources.page.rowLook
    val mixed = rememberMixedAddresses(hits, look.own, narrowed = false)
    CompositionLocalProvider(LocalEntriesOnRaised provides true) {
        LazyColumn(
            modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = InboxTokens.pageInset),
            verticalArrangement = Arrangement.spacedBy(EntryTokens.gap),
        ) {
            if (hits.isEmpty()) {
                // In line with the captions, which sit further in than the rows.
                item(key = EMPTY_KEY) {
                    Box(
                        Modifier.padding(horizontal = SheetTokens.inset - InboxTokens.pageInset),
                    ) { PageNote(room.loaded.status.emptySearchNote) }
                }
            }
            itemsIndexed(hits, key = { _, message -> message.id }) { index, message ->
                val model =
                    remember(message, look, room.dateFormatter, today, mixed) {
                        conversationRow(message, look, room.dateFormatter, today, mixed)
                    }
                ConversationRow(
                    message,
                    model,
                    Modifier.placesPreview(room.gestures.preview, message, inSearch = true),
                    neighbors = entryNeighbors(index, hits.size),
                    hold = room.gestures.hold(message, inSearch = true),
                    onCodeCopied = { room.gestures.codeCopied(message, model.read) },
                    onDate = { dated ->
                        // The sheet opens over the room, without the keyboard.
                        focus.clearFocus()
                        room.gestures.onDate(message, dated)
                    },
                ) {
                    // The message opens over the room, without the keyboard.
                    focus.clearFocus()
                    room.gestures.tap(message)
                }
            }
        }
    }
}

/**
 * Unless the keyboard is up, the bar under a typed search: Show and how many of the [listed] mail
 * match, which puts them in the list. It comes as soon as the keyboard starts to close, riding on
 * its edge, so it is in place the moment the keyboard is gone. It names no count while [status] says
 * the server has more, or while none match and it has not answered.
 */
@Composable
internal fun SearchResultsBar(
    listed: ListedMail,
    state: InboxState,
    status: InboxStatus,
    roomOpen: () -> Boolean,
) {
    // Only once the room is open and still, not while it opens, such as right after the field is tapped.
    if (keyboardHolds() || !roomOpen()) return
    val matches = listed.matching(state.matching).size
    val count =
        when {
            matches == 0 && status.busy -> FilterCount.Counting
            matches > 0 && status.hasMore -> FilterCount.Unknown
            else -> FilterCount.Known(matches.toLong())
        }
    ActionBar(
        BarAction(
            UiAction(
                count.showLabel,
                Res.drawable.symbol_search,
                enabled = matches > 0,
                onClick = state::showResults,
            ),
        ),
    )
}

/** Why a search shows no mail: it is not done, an account did not answer, or nothing matches. */
private val InboxStatus.emptySearchNote: String
    get() = if (busy) "Searching mail" else notice ?: "No matching mail"

/** Whether the keyboard is up or rising, rather than down or closing. */
@Composable
private fun keyboardHolds(): Boolean {
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
    val last = remember { IntArray(1) }
    val holds = keyboard > 0 && keyboard >= last[0]
    SideEffect { last[0] = keyboard }
    return holds
}

private const val EMPTY_KEY = "empty"

/** The senders of [hits] whose name or address holds every term of [query]. */
internal fun matchingPeople(
    hits: List<MailMessage>,
    query: String,
): List<MailSender> {
    val terms = query.trim().split(WHITESPACE)
    return hits
        .map { it.sender }
        .distinctBy { EmailAddressKey(it.address) }
        .filter { sender -> terms.all { sender.name.contains(it, true) || sender.address.contains(it, true) } }
}

private val WHITESPACE = Regex("\\s+")
