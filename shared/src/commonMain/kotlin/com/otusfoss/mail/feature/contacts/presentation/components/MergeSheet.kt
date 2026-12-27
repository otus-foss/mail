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
import com.otusfoss.core.designsystem.shared.controls.components.ButtonPair
import com.otusfoss.core.designsystem.shared.controls.elements.Chip
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.InfoText
import com.otusfoss.core.designsystem.shared.feedback.components.InfoTip
import com.otusfoss.core.designsystem.shared.overlays.components.OptionsItem
import com.otusfoss.core.designsystem.shared.overlays.components.OptionsMenu
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetInset
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.people.components.PersonAvatar
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.components.SettingToggleRow
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.controls.ControlTokens
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.feature.contacts.domain.BookKey
import com.otusfoss.mail.feature.contacts.domain.ContactBook
import com.otusfoss.mail.feature.contacts.domain.MergePlan
import com.otusfoss.mail.feature.contacts.presentation.icon
import com.otusfoss.mail.feature.contacts.presentation.owner
import com.otusfoss.mail.feature.contacts.presentation.pill
import com.otusfoss.mail.feature.contacts.presentation.title
import org.jetbrains.compose.resources.DrawableResource

/**
 * A preview of the card that merging makes, already filled in: tap the name or the book to pick
 * another, tap an address to leave it out, and choose whether the other cards go. Merge saves it;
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
    SheetFrame("Same person?", onDismiss) {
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
                    fontSize = SheetTokens.detailSize,
                )
                InfoTip(MergeInfo)
            }
            Column(Modifier.sheetRowInset()) {
                NameRow(plan, onChange)
                AddressRow(plan, onChange)
                BookRow(plan, books, onChange)
                if (plan.cards.size > 1) DeleteRow(plan, books, onChange)
            }
            ButtonPair(
                UiAction(alternative, onClick = onAlternative),
                // Cards without any address, such as ones with only numbers, have none to tick.
                UiAction("Merge", enabled = plan.addresses.isNotEmpty() || plan.choices.isEmpty()) { onMerge(plan) },
                Modifier.padding(SheetTokens.inset),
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
    MenuValueRow("Name", name, Res.drawable.symbol_person, choices.takeIf { named.size > 1 })
}

/** Every address on the cards as a chip; a tap leaves one out of the merged card or puts it back. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddressRow(
    plan: MergePlan,
    onChange: (MergePlan) -> Unit,
) {
    FlowRow(
        Modifier.padding(horizontal = PageTokens.textInset),
        horizontalArrangement = Arrangement.spacedBy(PageTokens.rowGap),
    ) {
        plan.choices.forEach { (card, address) ->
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
    MenuValueRow("Saved in", book.title(books), book.icon, choices.takeIf { books.size > 1 })
}

/** A row named [title] whose [value] opens a menu of [choices], or stands alone without them. */
@Composable
private fun MenuValueRow(
    title: String,
    value: String,
    icon: DrawableResource,
    choices: List<OptionsItem>?,
) {
    var open by remember { mutableStateOf(false) }
    SettingRow(title, onClick = { open = true }.takeIf { choices != null }, icon = icon) {
        Box {
            ValueButton(value)
            if (choices != null) OptionsMenu(choices, open) { open = false }
        }
    }
}

/** Whether the cards the merge does not save over are deleted; off unless turned on. */
@Composable
private fun DeleteRow(
    plan: MergePlan,
    books: List<ContactBook>,
    onChange: (MergePlan) -> Unit,
) {
    val name =
        plan.cards
            .filterNot { it == plan.target }
            .singleOrNull()
            ?.books
            ?.firstNotNullOfOrNull { key -> books.firstOrNull { it.key == key } }
            ?.title(books)
    SettingToggleRow(
        if (name != null) "Delete the $name card" else "Delete the other cards",
        plan.deleteOthers,
        { onChange(plan.copy(deleteOthers = it)) },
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
