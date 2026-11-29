package com.otusfoss.mail.feature.contacts.presentation.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ProvideTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.otusfoss.core.avatar.ContactAvatar
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_close
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBarHost
import com.otusfoss.core.designsystem.shared.controls.elements.IconButton
import com.otusfoss.core.designsystem.shared.controls.elements.IconButtonLook
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.input.elements.isKeyboardUp
import com.otusfoss.core.designsystem.shared.pages.components.belowControlPanel
import com.otusfoss.core.designsystem.shared.pages.components.pageSideInset
import com.otusfoss.core.designsystem.shared.panels.components.ChipPlacement
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanel
import com.otusfoss.core.designsystem.shared.panels.elements.PanelNavigation
import com.otusfoss.core.designsystem.shared.panels.elements.PanelNavigationIcon
import com.otusfoss.core.designsystem.shared.panels.elements.PanelTitle
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.layout.PanelTokens
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.ContactBook
import com.otusfoss.mail.feature.contacts.domain.ContactCard
import com.otusfoss.mail.feature.contacts.domain.ContactDraft
import com.otusfoss.mail.feature.contacts.presentation.ContactsState
import com.otusfoss.mail.feature.contacts.presentation.card
import com.otusfoss.mail.feature.contacts.presentation.components.ContactAvatarSheet
import com.otusfoss.mail.feature.contacts.presentation.components.ContactEditorBar
import com.otusfoss.mail.feature.contacts.presentation.components.ContactForm
import com.otusfoss.mail.feature.contacts.presentation.components.ContactLabels
import com.otusfoss.mail.feature.contacts.presentation.components.editorBarContext
import com.otusfoss.mail.feature.contacts.presentation.current
import com.otusfoss.mail.feature.contacts.presentation.deleteLabel
import com.otusfoss.mail.feature.contacts.presentation.inlineBytes
import com.otusfoss.mail.feature.contacts.presentation.look
import com.otusfoss.mail.feature.contacts.presentation.save
import com.otusfoss.mail.feature.contacts.presentation.withLabel

/**
 * Creates a contact, or edits the card [key]. The bar saves; its context names the address book
 * and opens the others the card can go to. ⋯ holds Save and add another and import. While the
 * keyboard is up there is no bar, so it never covers the field being typed in.
 */
@Composable
internal fun ContactEditorScreen(
    state: ContactsState,
    key: CardKey?,
    onClose: () -> Unit,
    onSaved: (CardKey) -> Unit,
) {
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = onClose)
    val existing = key?.let { state.card(state.current(it)) }
    // After Android restores Mail, the card shows up once contacts load; drafting before that would start blank.
    if (key != null && existing == null) {
        LaunchedEffect(state.snapshot) { if (state.snapshot != null) onClose() }
        return
    }
    var draft by remember(key) { mutableStateOf(state.startDraft(existing)) }
    var book by remember(key) { mutableStateOf(existing?.books?.firstOrNull() ?: state.defaultBook?.key) }
    val save: (Boolean) -> Unit = { andNext ->
        val target = book
        if (target != null) {
            val saved = state.save(draft, existing, target)
            if (andNext) draft = ContactDraft() else onSaved(saved)
        }
    }
    var editingAvatar by remember { mutableStateOf(false) }
    if (editingAvatar) AvatarSheet(draft, state, { draft = draft.withAvatar(it) }) { editingAvatar = false }
    ProvideTextStyle(panelTextStyle()) {
        ActionBarHost(
            bar =
                if (isKeyboardUp()) {
                    null
                } else {
                    {
                        ContactEditorBar(
                            draft,
                            editorBarContext(draft, state.targetBooks(existing), book) { book = it },
                            isNew = existing == null,
                            onSave = save,
                            onImport = { state.pickImport() }.takeIf { state.canTransfer },
                            onDiscard = onClose,
                        )
                    }
                },
            Modifier.fillMaxSize().belowControlPanel(),
        ) { barPadding ->
            Column(Modifier.fillMaxSize()) {
                EditorPanel(isNew = existing == null, onClose)
                ContactForm(
                    draft,
                    { draft = it },
                    ContactLabels(state.customLabels, { state.withLabel(it).size }, state::deleteLabel),
                    onEditAvatar = { editingAvatar = true },
                    modifier =
                        Modifier
                            .weight(1f)
                            .pageSideInset()
                            .verticalScroll(rememberScrollState())
                            .padding(barPadding)
                            .padding(vertical = PageTokens.contentInset),
                )
            }
        }
    }
}

/** The sheet that picks [draft]'s avatar, previewed with the draft's name and first address. */
@Composable
private fun AvatarSheet(
    draft: ContactDraft,
    state: ContactsState,
    onSave: (ContactAvatar?) -> Unit,
    onDismiss: () -> Unit,
) {
    ContactAvatarSheet(
        draft.fullName.ifEmpty { "New contact" },
        draft.emails.firstOrNull { it.value.isNotBlank() }?.value,
        draft.look(remember(draft.photo) { draft.photo?.inlineBytes() }),
        state.photoPicker,
        onSave,
        onDismiss,
    )
}

/** The panel over the form: its title and ✕, which discards like the bar's Discard. */
@Composable
private fun EditorPanel(
    isNew: Boolean,
    onClose: () -> Unit,
) {
    ContextPanel(
        placement = ChipPlacement.None,
        navigation = { PanelNavigation("Discard", onClose, icon = PanelNavigationIcon.Close) },
    ) { PanelTitle(if (isNew) "New contact" else "Edit contact", Modifier.padding(start = PanelTokens.titleStart)) }
}

/** The draft the editor opens with: the card's own fields, else a prefill handed over once, else blank. */
private fun ContactsState.startDraft(existing: ContactCard?): ContactDraft {
    if (existing != null) return ContactDraft.of(existing)
    val initial = prefill
    prefill = null
    return initial ?: ContactDraft()
}

/** The books the card can be saved to: any writable one for a new card, else one in the card's own account. */
private fun ContactsState.targetBooks(existing: ContactCard?): List<ContactBook> =
    writableBooks.filter {
        existing == null || (it.key.loginId == existing.key.loginId && it.key.accountId == existing.key.accountId)
    }
