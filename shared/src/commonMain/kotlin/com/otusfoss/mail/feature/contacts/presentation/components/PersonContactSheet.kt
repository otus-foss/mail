package com.otusfoss.mail.feature.contacts.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.avatar.shownName
import com.otusfoss.core.designsystem.mail.read.components.MailLine
import com.otusfoss.core.designsystem.mail.read.components.MailLineRow
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_edit
import com.otusfoss.core.designsystem.resources.symbol_group_add
import com.otusfoss.core.designsystem.resources.symbol_person
import com.otusfoss.core.designsystem.resources.symbol_person_add
import com.otusfoss.core.designsystem.resources.symbol_search
import com.otusfoss.core.designsystem.shared.contacts.components.PersonHeading
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.people.components.ChipAvatar
import com.otusfoss.core.designsystem.shared.rows.components.SheetRow
import com.otusfoss.core.designsystem.shared.rows.elements.RowCaption
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.ContactAddress
import com.otusfoss.mail.feature.contacts.domain.ContactCard
import com.otusfoss.mail.feature.contacts.domain.ContactDraft
import com.otusfoss.mail.feature.contacts.domain.DraftValue
import com.otusfoss.mail.feature.contacts.presentation.ContactsState
import com.otusfoss.mail.feature.contacts.presentation.addAddress
import com.otusfoss.mail.feature.contacts.presentation.avatar
import com.otusfoss.mail.feature.contacts.presentation.book
import com.otusfoss.mail.feature.contacts.presentation.person
import com.otusfoss.mail.feature.contacts.presentation.withAddress

/** A person's newest mail as [lines]: [onOpen] gets the index of a tapped one, and [onAll] shows the rest. */
internal class PersonRecentMail(
    val lines: List<MailLine>,
    val onOpen: (Int) -> Unit,
    val onAll: () -> Unit,
)

/** The pages a person's sheet closes for: a mail to them, the editor for a new contact, and a card. */
internal class PersonSheetNavigation(
    val onWrite: () -> Unit,
    val onNew: () -> Unit,
    val onOpen: (CardKey) -> Unit,
)

/**
 * Who a message names, and what the app offers for them: writing to them, their card or ways to save
 * the address, and their [mail]. While the address is not saved but a card has the same name, the
 * sheet asks about that card first. People are never merged by name alone; the user picks.
 */
@Composable
internal fun PersonContactSheet(
    person: ContactAddress,
    avatar: ChipAvatar,
    state: ContactsState,
    mail: PersonRecentMail,
    navigation: PersonSheetNavigation,
    onDismiss: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    val cards = state.withAddress(person.address)
    // Cards shown as one person open that person's page, and still list below.
    val saved = cards.distinctBy { state.person(it.key) ?: it.key }
    val writable = state.cards.filter { card -> !card.isGroup && card.books.any { state.book(it)?.canWrite == true } }
    val match =
        writable
            .firstOrNull { it.displayName.equals(person.name.trim(), ignoreCase = true) }
            .takeIf { saved.isEmpty() }
    val add = { card: ContactCard ->
        state.addAddress(card, person.address)
        state.notice = "Added to contact"
        onDismiss()
    }
    val create = {
        state.prefill = newDraft(person)
        navigation.onNew()
    }
    val pick = { picking = true }.takeIf { writable.isNotEmpty() }
    SheetFrame(shownName(person.name, person.address), onDismiss, showsTitle = match != null) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = SheetTokens.inset),
        ) {
            if (match != null) {
                SameNameOptions(person, match, navigation.onOpen, add, create)
            } else {
                PersonHeading(
                    saved.singleOrNull()?.avatar ?: avatar,
                    shownName(person.name, person.address),
                    person.address.takeIf { person.name.isNotBlank() },
                    listOfNotNull(
                        UiAction("Write", Res.drawable.symbol_edit, onClick = navigation.onWrite),
                        cardAction(saved, state.canSaveNew(), navigation.onOpen, create),
                    ),
                )
                if (cards.size > 1) SavedCards(cards, navigation.onOpen)
                RecentMail(mail)
            }
            if (saved.isEmpty() && pick != null) {
                SheetRow(Res.drawable.symbol_group_add, "Add to another contact", pick, opens = true)
            }
        }
        if (picking) PickContactSheet(person, writable, add) { picking = false }
    }
}

/** Whether a new contact can be saved: null until it is known whether the address is saved already. */
private fun ContactsState.canSaveNew(): Boolean? = if (snapshot != null || !loading) defaultBook != null else null

/**
 * Opens the one person in [saved] or starts a new card, which waits while [canSave] is null and is
 * null without a book to save it in. Several people are listed below instead, so it is null then.
 */
private fun cardAction(
    saved: List<ContactCard>,
    canSave: Boolean?,
    onOpen: (CardKey) -> Unit,
    onNew: () -> Unit,
): UiAction? =
    when (saved.size) {
        0 -> {
            UiAction("Save contact", Res.drawable.symbol_person_add, enabled = canSave == true, onClick = onNew)
                .takeIf { canSave != false }
        }

        1 -> {
            UiAction("Open contact", Res.drawable.symbol_person) { onOpen(saved.single().key) }
        }

        else -> {
            null
        }
    }

@Composable
private fun SavedCards(
    cards: List<ContactCard>,
    onOpen: (CardKey) -> Unit,
) {
    RowCaption("In your contacts", Modifier.sheetRowInset())
    cards.forEach { card -> CardRow(card) { onOpen(card.key) } }
}

@Composable
private fun RecentMail(mail: PersonRecentMail) {
    if (mail.lines.isNotEmpty()) RowCaption("Recent mail", Modifier.sheetRowInset())
    mail.lines.forEachIndexed { index, line ->
        MailLineRow(line, { mail.onOpen(index) }, inset = SheetTokens.inset)
    }
    SheetRow(Res.drawable.symbol_search, "Show all mail", mail.onAll, opens = true)
}

/** A draft named and addressed as the message names [person]. */
private fun newDraft(person: ContactAddress): ContactDraft {
    val words =
        person.name
            .trim()
            .split(' ')
            .filter { it.isNotEmpty() }
    return ContactDraft(
        given = words.dropLast(1).joinToString(" ").ifEmpty { words.firstOrNull().orEmpty() },
        surname = if (words.size > 1) words.last() else "",
        emails = listOf(DraftValue(value = person.address)),
    )
}
