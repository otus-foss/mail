package com.otusfoss.mail.feature.contacts.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.avatar.ui.presentation.toChipAvatar
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_call
import com.otusfoss.core.designsystem.shared.contacts.components.ContactFieldLook
import com.otusfoss.core.designsystem.shared.contacts.components.ContactFieldRow
import com.otusfoss.core.designsystem.shared.contacts.components.ContactHeader
import com.otusfoss.core.designsystem.shared.contacts.components.PrimaryStar
import com.otusfoss.core.designsystem.shared.feedback.components.InfoTip
import com.otusfoss.core.designsystem.shared.input.elements.FieldGroup
import com.otusfoss.core.designsystem.shared.input.elements.InputField
import com.otusfoss.core.designsystem.shared.input.elements.InputKind
import com.otusfoss.core.designsystem.shared.overlays.components.OptionsItem
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.mail.feature.contacts.domain.ContactDraft
import com.otusfoss.mail.feature.contacts.domain.ContactLabel
import com.otusfoss.mail.feature.contacts.domain.DraftValue
import com.otusfoss.mail.feature.contacts.presentation.inlineBytes
import com.otusfoss.mail.feature.contacts.presentation.look
import com.otusfoss.mail.feature.contacts.presentation.text

/**
 * The editor's fields: the avatar, which runs [onEditAvatar], name, addresses with a label and a
 * preferred star, numbers, and the optional fields, which stay hidden until added from one row of
 * + chips. The birthday opens date wheels.
 */
@Composable
internal fun ContactForm(
    draft: ContactDraft,
    onChange: (ContactDraft) -> Unit,
    knownLabels: ContactLabels,
    modifier: Modifier = Modifier,
    onEditAvatar: (() -> Unit)? = null,
) {
    // Set while the labels sheet is open; it labels the field whose menu opened it.
    var managing by remember { mutableStateOf<((ContactLabel) -> Unit)?>(null) }
    val labels = draft.labelNames(knownLabels)
    ContactLabelSheets(draft, onChange, knownLabels, labels, managing) { managing = null }
    val menu = LabelMenu(labels) { managing = it }
    // A label menu's choice can come after the draft changed, as when the labels sheet deleted a label first.
    val latest by rememberUpdatedState(draft)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(PageTokens.rowGap)) {
        val photo = remember(draft.photo) { draft.photo?.inlineBytes() }
        ContactHeader(draft.look(photo).toChipAvatar(), emptyList(), onEdit = onEditAvatar)
        NameRow(draft, onChange)
        EmailGroup(draft, onChange, menu) { onChange(latest.copy(emails = latest.emails.relabelled(it))) }
        PhoneGroup(draft, onChange, menu) { onChange(latest.copy(phones = latest.phones.relabelled(it))) }
        OrganizationRow(draft, onChange)
        var pickingBirthday by remember { mutableStateOf(false) }
        BirthdayField(draft, onChange, pickingBirthday) { pickingBirthday = it }
        NoteField(draft, onChange)
        AddFieldChips(draft, onChange) { pickingBirthday = true }
    }
}

/** What a field's label menu offers: the custom label [names], and [onManage], which opens the labels sheet. */
private class LabelMenu(
    val names: List<String>,
    val onManage: (relabel: (ContactLabel) -> Unit) -> Unit,
) {
    /** The menu for a field labelled [current]; [onPick] gives the field a label, here or from the sheet. */
    fun choices(
        current: ContactLabel,
        onPick: (ContactLabel) -> Unit,
    ): List<OptionsItem> = labelChoices(current, names, { onManage(onPick) }, onPick)
}

/** Known custom labels plus the ones typed in this form, so a second field can reuse one before saving. */
private fun ContactDraft.labelNames(known: ContactLabels): List<String> =
    (known.names + (emails + phones).mapNotNull { it.label.custom?.trim() })
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }

/** First and last name side by side. */
@Composable
private fun NameRow(
    draft: ContactDraft,
    onChange: (ContactDraft) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(PageTokens.rowGap)) {
        InputField("First name", draft.given, { onChange(draft.copy(given = it)) }, Modifier.weight(1f))
        InputField("Last name", draft.surname, { onChange(draft.copy(surname = it)) }, Modifier.weight(1f))
    }
}

/**
 * Every address, each checked as typed, with a label menu, ✕, and a star for the primary one. With
 * several addresses, a tip explains the star; with none starred, the first one is the primary.
 */
@Composable
private fun EmailGroup(
    draft: ContactDraft,
    onChange: (ContactDraft) -> Unit,
    menu: LabelMenu,
    relabel: (IndexedValue<ContactLabel>) -> Unit,
) {
    if (draft.emails.isEmpty()) return
    val firstIsPrimary = draft.emails.size > 1 && draft.emails.none { it.preferred }
    FieldGroup("Email", action = if (draft.emails.size > 1) ({ InfoTip(PrimaryInfo) }) else null) {
        draft.emails.forEachIndexed { index, email ->
            val update = { value: DraftValue -> onChange(draft.copy(emails = draft.emails.replaced(index, value))) }
            ContactFieldRow(
                email.value,
                { update(email.copy(value = it)) },
                "Email ${index + 1}",
                ContactFieldLook(
                    email.label.text,
                    menu.choices(email.label) { relabel(IndexedValue(index, it)) },
                    placeholder = "name@example.com",
                    kind = InputKind.Email,
                    error = "Not a valid email address".takeIf { email.isInvalidEmail },
                ),
                primary =
                    PrimaryStar(email.preferred || (index == 0 && firstIsPrimary)) {
                        val starred = draft.emails.mapIndexed { i, value -> value.copy(preferred = i == index) }
                        onChange(draft.copy(emails = starred))
                    },
                onRemove = { onChange(draft.copy(emails = draft.emails.filterIndexed { i, _ -> i != index })) },
            )
        }
    }
}

/** Every number, keeping only the characters people write numbers with, each with a label menu and ✕. */
@Composable
private fun PhoneGroup(
    draft: ContactDraft,
    onChange: (ContactDraft) -> Unit,
    menu: LabelMenu,
    relabel: (IndexedValue<ContactLabel>) -> Unit,
) {
    if (draft.phones.isEmpty()) return
    FieldGroup("Phone") {
        draft.phones.forEachIndexed { index, phone ->
            val update = { value: DraftValue -> onChange(draft.copy(phones = draft.phones.replaced(index, value))) }
            ContactFieldRow(
                phone.value,
                { update(phone.copy(value = it.filter(::isPhoneChar))) },
                "Phone ${index + 1}",
                ContactFieldLook(
                    phone.label.text,
                    menu.choices(phone.label) { relabel(IndexedValue(index, it)) },
                    placeholder = "+1 202 555 0143",
                    kind = InputKind.Phone,
                    icon = Res.drawable.symbol_call,
                ),
                onRemove = { onChange(draft.copy(phones = draft.phones.filterIndexed { i, _ -> i != index })) },
            )
        }
    }
}
