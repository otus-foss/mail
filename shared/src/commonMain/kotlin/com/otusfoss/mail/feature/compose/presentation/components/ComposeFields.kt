package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.otusfoss.core.designsystem.mail.compose.components.AddressInput
import com.otusfoss.core.designsystem.mail.compose.components.RecipientLine
import com.otusfoss.core.designsystem.mail.compose.elements.ComposeField
import com.otusfoss.core.designsystem.shared.people.components.PersonAvatar
import com.otusfoss.core.designsystem.shared.people.components.Recipient
import com.otusfoss.core.designsystem.shared.selection.components.Dropdown
import com.otusfoss.core.designsystem.shared.selection.components.PersonPickRow
import com.otusfoss.core.designsystem.shared.selection.components.PickMark
import com.otusfoss.core.designsystem.shared.selection.components.PickStyle
import com.otusfoss.core.designsystem.theme.tokens.people.AvatarTokens
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.HeaderField
import com.otusfoss.mail.feature.compose.presentation.HeaderFocus
import com.otusfoss.mail.feature.compose.presentation.RecipientField
import com.otusfoss.mail.feature.compose.presentation.recipients

/**
 * The header lines of a draft: To, then Cc and Bcc while [shown], then Subject. Each recipient line
 * shows chips and suggests people as the user types.
 */
@Composable
internal fun ComposeFields(
    state: ComposeState,
    shown: Set<RecipientField>,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        RecipientField.entries
            .filter { it == RecipientField.To || it in shown }
            .forEach { RecipientRow(state, it) }
        ComposeField(
            "Subject",
            state.draft.subject,
            { subject -> state.edit { it.copy(subject = subject) } },
            Modifier.focusRequester(rememberFocusOn(HeaderField.Subject, state.focus)),
        )
    }
}

/** Focuses the [line] it is given to once [focus] names it. */
@Composable
private fun rememberFocusOn(
    line: HeaderField,
    focus: HeaderFocus,
): FocusRequester {
    val requester = remember { FocusRequester() }
    LaunchedEffect(focus.next) {
        if (focus.next == line) {
            requester.requestFocus()
            focus.next = null
        }
    }
    return requester
}

@Composable
private fun RecipientRow(
    state: ComposeState,
    field: RecipientField,
) {
    val recipients = state.recipients
    Box {
        RecipientLine(
            field.name,
            state.draft.recipients(field).map { it.recipient() },
            AddressInput(
                recipients.typed.getValue(field),
                onTextChange = { recipients.type(field, it) },
                onCommit = { recipients.commit(field) },
                onRemoveLast = { recipients.removeLast(field) },
            ),
            onChipClick = { recipients.edit(field, it) },
            collapsedAfter = FOLDED_RECIPIENTS,
            focus = rememberFocusOn(field, state.focus),
        )
        val suggested =
            recipients.suggestions
                .takeIf { it.field == field }
                ?.people
                .orEmpty()
        if (suggested.isNotEmpty()) {
            Dropdown(recipients::dismissSuggestions, focusable = false) {
                suggested.forEach { person ->
                    SuggestedRecipient(person) { recipients.choose(field, person) }
                }
            }
        }
    }
}

@Composable
private fun SuggestedRecipient(
    person: MailSender,
    onSelect: () -> Unit,
) {
    PersonPickRow(
        person.shownName,
        person.address.takeIf { person.shownName != it },
        PickMark(false, style = PickStyle.Card),
        onSelect,
    ) { PersonAvatar(person.chipAvatar, AvatarTokens.menuSize) }
}

private fun MailSender.recipient(): Recipient =
    Recipient(shownName, chipAvatar, if (name.isBlank()) address else "$name, $address")

/** How many people a long recipient line shows before "+3 more". */
private const val FOLDED_RECIPIENTS = 2
