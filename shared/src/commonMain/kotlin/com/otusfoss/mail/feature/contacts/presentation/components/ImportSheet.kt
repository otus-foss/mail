package com.otusfoss.mail.feature.contacts.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_draft
import com.otusfoss.core.designsystem.resources.symbol_expand_less
import com.otusfoss.core.designsystem.resources.symbol_expand_more
import com.otusfoss.core.designsystem.shared.controls.components.SegmentedToggle
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetInset
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.core.designsystem.shared.rows.elements.RowCaption
import com.otusfoss.core.designsystem.shared.selection.components.PickMark
import com.otusfoss.core.designsystem.shared.selection.components.PickRow
import com.otusfoss.core.designsystem.shared.selection.components.PickStyle
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.core.jscontact.Card
import com.otusfoss.mail.feature.contacts.domain.ContactBook
import com.otusfoss.mail.feature.contacts.domain.ContactCard
import com.otusfoss.mail.feature.contacts.domain.ContactFile
import com.otusfoss.mail.feature.contacts.domain.ImportMode
import com.otusfoss.mail.feature.contacts.domain.ImportPlan
import com.otusfoss.mail.feature.contacts.domain.emailAddresses
import com.otusfoss.mail.feature.contacts.presentation.icon
import com.otusfoss.mail.feature.contacts.presentation.owner

/**
 * Confirms a vCard import: which book the cards go to, what happens to people already in it,
 * the cards the file holds, and the ones it could not read with why.
 */
@Composable
internal fun ImportSheet(
    file: ContactFile,
    books: List<ContactBook>,
    existing: List<ContactCard>,
    onImport: (ImportPlan, ImportMode) -> Unit,
    onDismiss: () -> Unit,
) {
    var book by remember { mutableStateOf(books.firstOrNull { it.isDefault } ?: books.firstOrNull()) }
    var mode by remember { mutableStateOf(ImportMode.Merge) }
    val plan = book?.let { ImportPlan(file.cards, it.key, existing, file.failures) }
    val count = plan?.count(mode) ?: 0
    SheetFrame(
        "Import contacts",
        onDismiss,
        done = UiAction("Import $count", enabled = count > 0, onClick = { if (plan != null) onImport(plan, mode) }),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(bottom = SheetTokens.inset),
        ) {
            SettingRow(
                file.name,
                onClick = null,
                Modifier.sheetRowInset(),
                description = cardCount(file.cards.size),
                icon = Res.drawable.symbol_draft,
            )
            RowCaption("Import into", Modifier.sheetRowInset())
            books.forEach { choice ->
                PickRow(
                    choice.name,
                    choice.owner(),
                    PickMark(choice.key == book?.key, style = PickStyle.Check),
                    { book = choice },
                ) { Symbol(choice.icon) }
            }
            val chosen = book
            if (chosen != null && plan != null) MatchedPeople(plan, chosen, mode) { mode = it }
            Failures(file.failures)
            Preview(file.cards, plan, mode)
        }
    }
}

/** For cards whose people are already in [book]: the toggle between the ways to import them. */
@Composable
private fun MatchedPeople(
    plan: ImportPlan,
    book: ContactBook,
    mode: ImportMode,
    onMode: (ImportMode) -> Unit,
) {
    val matched = plan.matched.size
    if (matched == 0) return
    val people = if (matched == 1) "1 person is" else "$matched people are"
    RowCaption("$people already in ${book.name}", Modifier.sheetRowInset())
    SegmentedToggle(
        ImportMode.entries.map { it.label },
        mode.ordinal,
        { onMode(ImportMode.entries[it]) },
        Modifier.sheetInset(),
    )
    SheetNote(mode.note, Modifier.padding(top = PageTokens.rowGap))
}

/** The cards the file could not read, by position when known, with why. */
@Composable
private fun Failures(failures: List<Pair<Int, String>>) {
    if (failures.isEmpty()) return
    RowCaption("${cardCount(failures.size)} can’t be read", Modifier.sheetRowInset())
    failures.forEach { (position, reason) -> SheetNote(if (position > 0) "Card $position: $reason" else reason) }
}

/**
 * Every card by name over its addresses, folded away until the heading is tapped. A card whose person
 * is already in the book carries [mode] as its label.
 */
@Composable
private fun Preview(
    cards: List<Card>,
    plan: ImportPlan?,
    mode: ImportMode,
) {
    if (cards.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.sheetRowInset()) {
        SettingRow(
            if (expanded) "Hide preview" else "Show preview",
            onClick = { expanded = !expanded },
            icon = if (expanded) Res.drawable.symbol_expand_less else Res.drawable.symbol_expand_more,
        )
        Collapsible(expanded) {
            Column {
                cards.forEach { card ->
                    PreviewRow(
                        card,
                        plan?.emailAddresses(card, mode) ?: card.emailAddresses,
                        mode.label.takeIf { plan?.match(card) != null },
                    )
                }
            }
        }
    }
}

/** A card's name over its [addresses], one a line; without a name the first address is the title. */
@Composable
private fun PreviewRow(
    card: Card,
    addresses: List<String>,
    label: String?,
) {
    val name = card.name?.full ?: addresses.firstOrNull() ?: "No name"
    val others = addresses.filterNot { it == name }.joinToString("\n")
    SettingRow(name, onClick = null, description = others.ifEmpty { null }) {
        if (label != null) ValueButton(label)
    }
}

/** A small `text2` note under a part of the sheet. */
@Composable
private fun SheetNote(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text, modifier.sheetInset(), color = OtusColors.text2, fontSize = SheetTokens.detailSize)
}

private fun cardCount(count: Int): String = if (count == 1) "1 card" else "$count cards"
