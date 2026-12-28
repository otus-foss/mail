package com.otusfoss.mail.feature.contacts.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_cake
import com.otusfoss.core.designsystem.resources.symbol_call
import com.otusfoss.core.designsystem.resources.symbol_cloud_off
import com.otusfoss.core.designsystem.resources.symbol_group
import com.otusfoss.core.designsystem.resources.symbol_group_remove
import com.otusfoss.core.designsystem.resources.symbol_notes
import com.otusfoss.core.designsystem.shared.contacts.components.ContactEntry
import com.otusfoss.core.designsystem.shared.contacts.components.ContactHeader
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.OptionsItem
import com.otusfoss.core.designsystem.shared.overlays.components.OptionsMenu
import com.otusfoss.core.designsystem.shared.pages.components.PageNote
import com.otusfoss.core.designsystem.shared.rows.components.CollapsibleValue
import com.otusfoss.core.designsystem.shared.rows.components.EntryTaps
import com.otusfoss.core.designsystem.shared.rows.elements.RowButton
import com.otusfoss.core.designsystem.shared.rows.elements.RowCaption
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.rows.EntryTokens
import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.CardSync
import com.otusfoss.mail.feature.contacts.domain.ContactBook
import com.otusfoss.mail.feature.contacts.domain.ContactCard
import com.otusfoss.mail.feature.contacts.domain.ContactPerson
import com.otusfoss.mail.feature.contacts.domain.ContactWriteFailure
import com.otusfoss.mail.feature.contacts.domain.birthday
import com.otusfoss.mail.feature.contacts.domain.firstNote
import com.otusfoss.mail.feature.contacts.presentation.avatar
import com.otusfoss.mail.feature.contacts.presentation.formatPhone
import com.otusfoss.mail.feature.contacts.presentation.groupAvatar
import com.otusfoss.mail.feature.contacts.presentation.icon
import com.otusfoss.mail.feature.contacts.presentation.owner
import com.otusfoss.mail.feature.contacts.presentation.peopleCount
import com.otusfoss.mail.feature.contacts.presentation.text

/**
 * A person's values in titled groups: addresses; then numbers, birthday, groups, and note
 * together under Details, each marked by its icon; then where it is saved.
 */
@Composable
internal fun ContactDetails(
    facts: PersonFacts,
    onWriteTo: (String) -> Unit,
    onCopyNumber: (String) -> Unit,
    onOpen: (CardKey) -> Unit,
    onSaveElsewhere: () -> Unit,
    modifier: Modifier = Modifier,
    onEditAvatar: (() -> Unit)? = null,
    onDiscard: () -> Unit = {},
) {
    val person = facts.person
    Column(modifier) {
        RefusedRow(facts, onSaveElsewhere, onDiscard)
        ContactHeader(person.avatar, listOfNotNull(person.main.role), onEdit = onEditAvatar)
        if (facts.ownAvatar) PageNote("This is you. Mail shows this avatar wherever your address appears.")
        EmailRows(person, onWriteTo)
        DetailRows(facts, onCopyNumber)
        SavedInRows(facts, onOpen)
        if (person.cards.size > 1) {
            PageNote("Shown as one person. The cards stay separate on your server.")
        }
    }
}

/** What [RefusedRow] shows, kept together so it stays whole while it folds away. */
private data class Refusal(
    val reason: ContactWriteFailure,
    val saveTo: ContactBook?,
    val discardable: Boolean,
)

/**
 * Says a change was not saved and why, offering another book when one can take the card, and to
 * discard a refused edit. With the latter the buttons sit under the text, where large fonts have room.
 */
@Composable
private fun RefusedRow(
    facts: PersonFacts,
    onSaveElsewhere: () -> Unit,
    onDiscard: () -> Unit,
) {
    val reason = facts.person.cards.firstNotNullOfOrNull { (it.sync as? CardSync.Refused)?.reason }
    CollapsibleValue(reason?.let { Refusal(it, facts.saveElsewhere, facts.discardable) }) { refusal ->
        val save: @Composable () -> Unit = {
            refusal.saveTo?.let { RowButton("Save to ${it.name}", onSaveElsewhere) }
        }
        val buttons: @Composable () -> Unit = {
            FlowRow(
                Modifier.padding(top = PageTokens.rowGap),
                horizontalArrangement = Arrangement.spacedBy(PageTokens.rowGap),
                verticalArrangement = Arrangement.spacedBy(PageTokens.rowGap),
            ) {
                save()
                RowButton("Discard change", onDiscard)
            }
        }
        SettingRow(
            "Not saved",
            onClick = null,
            description = refusal.reason.text(),
            icon = Res.drawable.symbol_cloud_off,
            below = buttons.takeIf { refusal.discardable },
        ) { if (!refusal.discardable) save() }
    }
}

/** One row per address, each writing to it. With several, the one Mail fills in first says so. */
@Composable
private fun EmailRows(
    person: ContactPerson,
    onWriteTo: (String) -> Unit,
) {
    if (person.emails.isEmpty()) return
    val primary = person.emails.first().takeIf { person.emails.size > 1 }
    RowCaption("Email")
    person.emails.forEach { email ->
        SettingRow(
            email.value,
            onClick = { onWriteTo(email.value) },
            description = "Primary".takeIf { email == primary },
        ) { ValueButton(email.label.text) }
    }
}

/** Numbers, birthday, groups, and note, each marked by its icon; tapping a number copies it. */
@Composable
private fun DetailRows(
    facts: PersonFacts,
    onCopyNumber: (String) -> Unit,
) {
    val cards = facts.person.cards.map { it.card }
    val phones =
        facts.person.cards
            .flatMap { it.phones }
            .distinctBy { it.value }
    val others =
        listOfNotNull(
            cards.firstNotNullOfOrNull { it.birthday }?.let { Res.drawable.symbol_cake to it.text() },
            facts.groups
                .takeIf { it.isNotEmpty() }
                ?.let { groups -> Res.drawable.symbol_group to groups.joinToString(", ") { it.displayName } },
            cards.firstNotNullOfOrNull { it.firstNote }?.let { Res.drawable.symbol_notes to it },
        )
    if (phones.isEmpty() && others.isEmpty()) return
    RowCaption("Details")
    phones.forEach { phone ->
        SettingRow(
            formatPhone(phone.value),
            onClick = { onCopyNumber(phone.value) },
            icon = Res.drawable.symbol_call,
        ) { ValueButton(phone.label.text) }
    }
    others.forEach { (icon, text) -> SettingRow(text, onClick = null, icon = icon) }
}

/** Each book holding a card; with several cards, tapping one opens that card alone. */
@Composable
private fun SavedInRows(
    facts: PersonFacts,
    onOpen: (CardKey) -> Unit,
) {
    val cards = facts.person.cards
    val saved = cards.flatMap { card -> facts.booksOf(card).map { card to it } }
    if (saved.isEmpty()) return
    RowCaption("Saved in")
    saved.forEach { (card, book) ->
        SettingRow(
            book.name,
            onClick = { onOpen(card.key) }.takeIf { cards.size > 1 },
            description = listOfNotNull(book.owner(), "Read-only".takeUnless { book.canWrite }).joinToString(" · "),
        )
    }
}

/**
 * A group's members, each opening their own page. Holding one offers to take them out of the
 * group, through [onRemove], when the group can change. An empty group says how to fill it.
 */
@Composable
internal fun GroupMembers(
    group: ContactCard,
    members: List<ContactPerson>,
    onOpen: (CardKey) -> Unit,
    onRemove: ((ContactPerson) -> Unit)?,
    modifier: Modifier = Modifier,
    onEditAvatar: (() -> Unit)? = null,
) {
    Column(modifier) {
        ContactHeader(
            group.groupAvatar,
            listOf(peopleCount(members.size)),
            onEdit = onEditAvatar,
        )
        if (members.isEmpty()) {
            PageNote("No one in this group yet.")
        }
        Column(verticalArrangement = Arrangement.spacedBy(EntryTokens.gap)) {
            members.forEach { person ->
                // Keyed, so a removed member's menu leaves with them.
                key(person.main.key) { GroupMember(person, onOpen, onRemove) }
            }
        }
    }
}

@Composable
private fun GroupMember(
    person: ContactPerson,
    onOpen: (CardKey) -> Unit,
    onRemove: ((ContactPerson) -> Unit)?,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        ContactEntry(
            person.name,
            person.emails.firstOrNull()?.value ?: "No address",
            person.avatar,
            EntryTaps({ onOpen(person.main.key) }, onRemove?.let { { open = true } }),
        )
        if (onRemove != null) {
            val remove =
                OptionsItem.Action(
                    UiAction("Remove from group", Res.drawable.symbol_group_remove, onClick = {
                        onRemove(person)
                    }),
                )
            OptionsMenu(listOf(remove), open) { open = false }
        }
    }
}

private fun ContactWriteFailure.text(): String =
    when (this) {
        ContactWriteFailure.ReadOnly -> "This address book stopped allowing changes."
        ContactWriteFailure.Refused -> "The server refused the change."
        ContactWriteFailure.Offline -> "It syncs when you’re back online."
        ContactWriteFailure.Failing -> "The server kept failing to save the change."
    }
