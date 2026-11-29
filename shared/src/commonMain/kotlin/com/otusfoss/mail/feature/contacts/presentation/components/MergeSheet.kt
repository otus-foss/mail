package com.otusfoss.mail.feature.contacts.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_person
import com.otusfoss.core.designsystem.shared.contacts.components.ContactValueRow
import com.otusfoss.core.designsystem.shared.controls.components.ButtonPair
import com.otusfoss.core.designsystem.shared.controls.elements.Chip
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.InfoText
import com.otusfoss.core.designsystem.shared.feedback.components.InfoTip
import com.otusfoss.core.designsystem.shared.overlays.components.OptionsItem
import com.otusfoss.core.designsystem.shared.overlays.components.OptionsMenu
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetInset
import com.otusfoss.core.designsystem.shared.people.components.PersonAvatar
import com.otusfoss.core.designsystem.shared.rows.components.RowDensity
import com.otusfoss.core.designsystem.shared.rows.components.RowGroup
import com.otusfoss.core.designsystem.shared.selection.components.PickMark
import com.otusfoss.core.designsystem.shared.selection.components.PickRow
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.controls.ControlTokens
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.feature.contacts.domain.BookKey
import com.otusfoss.mail.feature.contacts.domain.ContactBook
import com.otusfoss.mail.feature.contacts.domain.MergePlan
import com.otusfoss.mail.feature.contacts.presentation.icon
import com.otusfoss.mail.feature.contacts.presentation.owner
import com.otusfoss.mail.feature.contacts.presentation.pill
import org.jetbrains.compose.resources.DrawableResource

/**
 * A preview of the card that merging makes, already filled in: tap the name or the book to pick
 * another, tap an address to leave it out, and tick whether the other cards go. Merge saves it;
 * [alternative] is the other way out, such as Show as one, which joins the cards only in Otus,
 * or Show separately for cards already joined that way.
 */
@Composable
internal fun MergeSheet(
    plan: MergePlan,
    books: List<ContactBook>,
    onChange: (MergePlan) -> Unit,
    alternative: String,
    onAlternative: () -> Unit,
    onMerge: (MergePlan) -> Unit,
    onDismiss: () -> Unit,
) {
    val bookOf = { key: BookKey -> books.firstOrNull { it.key == key } }
    SheetFrame(
        "Same person?",
        onDismiss,
        done = null,
        closeButton = true,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(SheetTokens.gap),
        ) {
            val sources = plan.cards.mapNotNull { card -> card.books.firstNotNullOfOrNull(bookOf)?.name }.distinct()
            Row(Modifier.sheetInset(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "From ${plan.cards.size} cards: ${sources.joinToString(", ")}",
                    Modifier.weight(1f),
                    color = OtusColors.text2,
                )
                InfoTip(MergeInfo)
            }
            RowGroup(
                buildList<@Composable () -> Unit> {
                    add { NameRow(plan, onChange) }
                    add { AddressRow(plan, onChange) }
                    add { BookRow(plan, books, onChange) }
                    if (plan.cards.size > 1) add { DeleteRow(plan, bookOf, onChange) }
                },
                Modifier.sheetInset(),
            )
            ButtonPair(
                UiAction(alternative, onClick = onAlternative),
                UiAction("Merge", enabled = plan.addresses.isNotEmpty(), onClick = { onMerge(plan) }),
                Modifier.sheetInset().padding(SheetTokens.inset),
            )
        }
    }
}

/** The merged card's name; with more than one to choose from, a tap offers the others. */
@Composable
private fun NameRow(
    plan: MergePlan,
    onChange: (MergePlan) -> Unit,
) {
    val named = plan.cards.filter { it.hasName }.distinctBy { it.displayName }
    val name =
        plan.cards
            .firstOrNull { it.key == plan.name }
            ?.takeIf { it.hasName }
            ?.displayName ?: "No name"
    val choices =
        named.map { card ->
            val choose = UiAction(card.displayName, Res.drawable.symbol_person) { onChange(plan.copy(name = card.key)) }
            OptionsItem.Action(choose, current = card.key == plan.name)
        }
    MenuValueRow(name, "Name", Res.drawable.symbol_person, choices.takeIf { named.size > 1 })
}

/** Every address on the cards as a chip; a tap leaves one out of the merged card or puts it back. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddressRow(
    plan: MergePlan,
    onChange: (MergePlan) -> Unit,
) {
    val addresses =
        plan.cards
            .flatMap { card -> card.emails.map { card to it.value } }
            .distinctBy { it.second.lowercase() }
    FlowRow(
        Modifier.padding(horizontal = SheetTokens.inset - Spacing.iconGap),
        horizontalArrangement = Arrangement.spacedBy(Spacing.inlineGap),
    ) {
        addresses.forEach { (card, address) ->
            val on = address in plan.addresses
            val toggled = if (on) plan.addresses - address else plan.addresses + address
            Chip(address, { onChange(plan.copy(addresses = toggled)) }, selected = on) {
                PersonAvatar(card.pill(address).avatar, ControlTokens.chipAvatarSize)
            }
        }
    }
}

/** The book the merged card is saved in; a tap lists every book it can go to, by account. */
@Composable
private fun BookRow(
    plan: MergePlan,
    books: List<ContactBook>,
    onChange: (MergePlan) -> Unit,
) {
    val book = books.firstOrNull { it.key == plan.book } ?: return
    val choices =
        books.groupBy { it.owner() }.flatMap { (owner, owned) ->
            listOf(OptionsItem.Caption(owner)) +
                owned.map { other ->
                    val choose = UiAction(other.name, other.icon) { onChange(plan.copy(book = other.key)) }
                    OptionsItem.Action(choose, current = other.key == plan.book)
                }
        }
    MenuValueRow(book.name, "Saved in · ${book.owner()}", book.icon, choices.takeIf { books.size > 1 })
}

/** A value row that opens a menu of [choices] when tapped, and does nothing on a tap without them. */
@Composable
private fun MenuValueRow(
    title: String,
    subtitle: String,
    icon: DrawableResource,
    choices: List<OptionsItem>?,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        ContactValueRow(title, subtitle, icon = icon, onClick = { open = true }.takeIf { choices != null })
        if (open && choices != null) OptionsMenu(choices) { open = false }
    }
}

/** Whether the cards the merge does not save over are deleted; off unless ticked. */
@Composable
private fun DeleteRow(
    plan: MergePlan,
    bookOf: (BookKey) -> ContactBook?,
    onChange: (MergePlan) -> Unit,
) {
    val name =
        plan.cards
            .filterNot { it == plan.target }
            .singleOrNull()
            ?.books
            ?.firstNotNullOfOrNull(bookOf)
            ?.name
    PickRow(
        if (name != null) "Delete the $name card" else "Delete the other cards",
        null,
        PickMark(plan.deleteOthers, multiple = true),
        { onChange(plan.copy(deleteOthers = !plan.deleteOthers)) },
        density = RowDensity.Compact,
    )
}

private val MergeInfo =
    InfoText(
        "Merge or show as one",
        listOf(
            "Merge saves one card with what you picked, in the book you chose. Other contact apps see it too.",
            "Show as one leaves the cards as they are on your server and only lists them as one person " +
                "in Otus.",
        ),
    )
