package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import com.otusfoss.core.designsystem.shared.controls.elements.Chip
import com.otusfoss.core.designsystem.shared.filters.components.FilterCard
import com.otusfoss.core.designsystem.shared.filters.components.FilterGroup
import com.otusfoss.core.designsystem.shared.filters.components.FilterSection
import com.otusfoss.core.designsystem.shared.forms.components.AddressInput
import com.otusfoss.core.designsystem.shared.forms.components.RecipientLine
import com.otusfoss.core.designsystem.shared.forms.elements.FormRowStyle
import com.otusfoss.core.designsystem.shared.people.components.PersonAvatar
import com.otusfoss.core.designsystem.shared.selection.components.Dropdown
import com.otusfoss.core.designsystem.shared.selection.components.PickMark
import com.otusfoss.core.designsystem.shared.selection.components.PickRow
import com.otusfoss.core.designsystem.shared.selection.components.PickStyle
import com.otusfoss.core.designsystem.shared.selection.components.keptInView
import com.otusfoss.core.designsystem.shared.selection.components.rememberSuggestionKeys
import com.otusfoss.core.designsystem.theme.tokens.overlays.MenuTokens
import com.otusfoss.core.designsystem.theme.tokens.people.AvatarTokens
import com.otusfoss.mail.core.messages.domain.RecipientField
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import com.otusfoss.mail.core.messages.presentation.label
import com.otusfoss.mail.core.settings.presentation.label
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.presentation.FilterOptions
import com.otusfoss.mail.feature.inbox.presentation.FilterPeopleSearch
import com.otusfoss.mail.feature.inbox.presentation.FilterPerson
import com.otusfoss.mail.feature.inbox.presentation.hasRecipient
import com.otusfoss.mail.feature.inbox.presentation.hasSender
import com.otusfoss.mail.feature.inbox.presentation.typed
import com.otusfoss.mail.feature.inbox.presentation.withRecipient
import com.otusfoss.mail.feature.inbox.presentation.withSender

/** What the People card types into: each line's search and the people their text matches. */
internal class PeopleSearches(
    val senders: FilterPeopleSearch,
    val recipients: FilterPeopleSearch,
    val people: FilterPeople,
)

/**
 * The People card's From and To lines, typed in as a draft's recipient lines are, then "Received
 * in" while someone is picked in To. A page of the user's own mail has no From line. The draft
 * keeps its fields while the chips are hidden.
 */
@Composable
internal fun PeopleSection(
    draft: InboxFilters,
    options: FilterOptions,
    searches: PeopleSearches,
    onEdit: FilterEdit,
    modifier: Modifier = Modifier,
) {
    FilterGroup("People", modifier) {
        FilterCard { PeopleInputs(draft, options, searches, onEdit) }
    }
    if (draft.sentTo.isNotEmpty() || draft.to.isNotEmpty()) {
        FilterSection("Received in") {
            RecipientField.entries.forEach { field ->
                val on = field in draft.receivedIn
                Chip(
                    field.label,
                    { onEdit { it.withField(field, !on) } },
                    selected = on,
                )
            }
        }
    }
}

@Composable
private fun PeopleInputs(
    draft: InboxFilters,
    options: FilterOptions,
    searches: PeopleSearches,
    onEdit: FilterEdit,
) {
    val people = searches.people
    Column {
        if (options.offersFrom) {
            FilterPeopleLine(
                "From",
                pickedSenders(draft, people.senders),
                searches.senders,
                people.senders,
                draft::hasSender,
                { person -> onEdit { it.withSender(person, true) } },
                onEdit,
            )
        }
        FilterPeopleLine(
            "To",
            pickedRecipients(draft, options, people.recipients),
            searches.recipients,
            people.recipients,
            draft::hasRecipient,
            { person -> onEdit { it.withRecipient(person, true) } },
            onEdit,
        )
    }
}

/**
 * A line of chips for the [picked] people and a field after them. Typing lists the [people] its
 * text matches who are not [isPicked], and tapping one picks them. Enter, or leaving the line,
 * picks a typed address; backspace in the empty field removes the last chip, and tapping a chip
 * takes it back into the field to change, as a draft's recipient line does.
 */
@Composable
private fun FilterPeopleLine(
    label: String,
    picked: List<PickedPerson>,
    search: FilterPeopleSearch,
    people: List<FilterPerson>,
    isPicked: (FilterPerson) -> Boolean,
    onPick: (FilterPerson) -> Unit,
    onEdit: FilterEdit,
) {
    val pick = { person: FilterPerson ->
        onPick(person)
        search.clear()
    }
    val matches = if (search.suggesting) people.filterNot(isPicked) else emptyList()
    val keys = rememberSuggestionKeys(matches, search.text, onChoose = pick, onDismiss = search::dismiss)
    Box(keys.field) {
        RecipientLine(
            label,
            picked.map { it.recipient },
            AddressInput(
                search.text,
                onTextChange = search::search,
                onCommit = {
                    val person = people.typed(search.text)
                    if (person == null) search.dismiss() else pick(person)
                },
                onRemoveLast = {
                    val last = picked.lastOrNull()
                    if (last != null) onEdit(last.remove)
                },
            ),
            onChipClick = { index ->
                val chip = picked[index]
                onEdit(chip.remove)
                // The address, not the name, so leaving the line picks the person again.
                search.search(chip.address)
            },
            style = FormRowStyle.Card,
        )
        if (matches.isNotEmpty()) {
            Dropdown(
                search::dismiss,
                Modifier.heightIn(max = MenuTokens.suggestionsMaxHeight),
                focusable = false,
            ) {
                matches.forEach { person ->
                    FilterPersonChoice(person, person == keys.highlighted) { pick(person) }
                }
            }
        }
    }
}

@Composable
private fun FilterPersonChoice(
    person: FilterPerson,
    highlighted: Boolean,
    onPick: () -> Unit,
) {
    PickRow(
        person.own?.address ?: person.label,
        person.subline,
        PickMark(highlighted, style = PickStyle.Card),
        onPick,
        Modifier.keptInView(highlighted),
    ) {
        val avatar = chipAvatar(person.avatar, person.name, person.addresses.first())
        PersonAvatar(avatar, AvatarTokens.menuSize)
    }
}

/**
 * Where the People card sits on its [page], so a press elsewhere on the page can leave the card's
 * lines: the suggestions do not take focus, so only leaving the field closes them.
 */
internal class PeopleCardArea {
    var page: LayoutCoordinates? = null
    var card: LayoutCoordinates? = null

    /** Whether [offset], from the page's corner, lands on the card. */
    fun holds(offset: Offset): Boolean {
        val pageCoordinates = page?.takeIf { it.isAttached }
        val cardCoordinates = card?.takeIf { it.isAttached }
        return pageCoordinates != null &&
            cardCoordinates != null &&
            pageCoordinates.localBoundingBoxOf(cardCoordinates).contains(offset)
    }
}
