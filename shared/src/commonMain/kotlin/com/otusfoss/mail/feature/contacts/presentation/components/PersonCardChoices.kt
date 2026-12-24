package com.otusfoss.mail.feature.contacts.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_person_add
import com.otusfoss.core.designsystem.shared.contacts.components.ContactRow
import com.otusfoss.core.designsystem.shared.controls.elements.ActionButton
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetInset
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.rows.elements.SectionCaption
import com.otusfoss.core.designsystem.shared.selection.components.PickerSearch
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.ContactAddress
import com.otusfoss.mail.feature.contacts.domain.ContactCard
import com.otusfoss.mail.feature.contacts.presentation.avatar

/** Whether [match], a card with the name of [person], is theirs: add the address to it, or make a new contact. */
@Composable
internal fun SameNameOptions(
    person: ContactAddress,
    match: ContactCard,
    onOpen: (CardKey) -> Unit,
    onAdd: (ContactCard) -> Unit,
    onNew: () -> Unit,
) {
    PersonAddress(person.address)
    SectionCaption("Maybe already in your contacts", Modifier.sheetRowInset())
    CardRow(match) { onOpen(match.key) }
    ActionButton(
        "Add this address there",
        { onAdd(match) },
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PageTokens.floatInset, vertical = PageTokens.rowGap),
        primary = true,
    )
    SettingRow("New contact", onNew, Modifier.sheetRowInset(), icon = Res.drawable.symbol_person_add)
}

/** A page of the person's sheet that searches [contacts] for the one to add their address to. */
@Composable
internal fun PickContactSheet(
    person: ContactAddress,
    contacts: List<ContactCard>,
    onAdd: (ContactCard) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val shown = contacts.filter { query.isBlank() || it.displayName.contains(query, ignoreCase = true) }
    SheetFrame(shownName(person.name, person.address), onDismiss) {
        Column(Modifier.fillMaxWidth()) {
            PersonAddress(person.address)
            PickerSearch(
                query,
                { query = it },
                "Search people",
                Modifier.padding(horizontal = PageTokens.floatInset, vertical = PageTokens.rowGap),
            )
            LazyColumn(Modifier.weight(1f)) {
                items(shown, key = { it.key.toString() }) { card ->
                    CardRow(card) { onAdd(card) }
                }
            }
        }
    }
}

/** A contact in a sheet, by name over its first address. */
@Composable
internal fun CardRow(
    card: ContactCard,
    onClick: () -> Unit,
) {
    val address = card.emails.firstOrNull()?.value ?: "No address"
    ContactRow(card.displayName, address, card.avatar, onClick, Modifier.sheetRowInset())
}

/** The address under a sheet title that names the person. */
@Composable
private fun PersonAddress(address: String) {
    Text(
        address,
        Modifier.sheetInset().fillMaxWidth(),
        color = OtusColors.text2,
        fontSize = SheetTokens.detailSize,
        textAlign = TextAlign.Center,
    )
}
