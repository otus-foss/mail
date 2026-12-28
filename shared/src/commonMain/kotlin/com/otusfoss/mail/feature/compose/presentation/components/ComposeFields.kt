package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import com.otusfoss.core.designsystem.shared.forms.components.AddressInput
import com.otusfoss.core.designsystem.shared.forms.components.FoldedRecipients
import com.otusfoss.core.designsystem.shared.forms.components.RecipientLine
import com.otusfoss.core.designsystem.shared.forms.elements.FormField
import com.otusfoss.core.designsystem.shared.people.components.PersonAvatar
import com.otusfoss.core.designsystem.shared.people.components.Recipient
import com.otusfoss.core.designsystem.shared.selection.components.Dropdown
import com.otusfoss.core.designsystem.shared.selection.components.PersonPickRow
import com.otusfoss.core.designsystem.shared.selection.components.PickMark
import com.otusfoss.core.designsystem.shared.selection.components.PickStyle
import com.otusfoss.core.designsystem.shared.selection.components.keptInView
import com.otusfoss.core.designsystem.shared.selection.components.rememberSuggestionKeys
import com.otusfoss.core.designsystem.theme.motion.LocalMotionScale
import com.otusfoss.core.designsystem.theme.motion.Motion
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
 * shows chips and suggests people as the user types. Once the draft has people and the cursor is
 * elsewhere, their lines fold into one that names them; a line with an unfinished address stays open.
 */
@Composable
internal fun ComposeFields(
    state: ComposeState,
    shown: Set<RecipientField>,
    modifier: Modifier = Modifier,
) {
    val focus = state.focus
    LaunchedEffect(focus.next) { if (focus.next is RecipientField) focus.open = true }
    val people = state.draft.foldedPeople().takeIf { !focus.open && state.recipients.unfinished.isEmpty() }
    Column(modifier) {
        FoldingLines(people, { focus.open = true }) {
            RecipientField.entries
                .filter { it == RecipientField.To || it in shown }
                .forEach { RecipientRow(state, it) }
        }
        FormField(
            "Subject",
            state.draft.subject,
            { subject -> state.edit { it.copy(subject = subject) } },
            Modifier.focusRequester(rememberFocusOn(HeaderField.Subject, focus)).foldsPeople(focus),
        )
    }
}

/** The [people] on one line while there are any, else the [lines]; each unrolls out of the other. */
@Composable
private fun FoldingLines(
    people: FoldedPeople?,
    onUnfold: () -> Unit,
    lines: @Composable () -> Unit,
) {
    val scale = LocalMotionScale.current
    AnimatedContent(
        people,
        transitionSpec = {
            fadeIn(Motion.tween(scale = scale)) togetherWith fadeOut(Motion.tween(scale = scale)) using
                SizeTransform { _, _ -> Motion.tween(scale = scale) }
        },
        contentKey = { it != null },
        label = "Lines of people",
    ) { folded ->
        if (folded == null) {
            Column { lines() }
        } else {
            FoldedRecipients(RecipientField.To.name, folded.names, onUnfold, hidden = folded.hidden)
        }
    }
}

/** Folds the lines of people once the cursor comes here. */
internal fun Modifier.foldsPeople(focus: HeaderFocus): Modifier = onFocusChanged { if (it.hasFocus) focus.open = false }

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
    val suggested = recipients.suggestions.people(field)
    val keys =
        rememberSuggestionKeys(
            suggested,
            recipients.typed.getValue(field),
            onChoose = { recipients.choose(field, it) },
            onDismiss = recipients.suggestions::dismiss,
        )
    Box(Modifier.onFocusChanged { if (it.hasFocus) state.focus.open = true }.then(keys.field)) {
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
            problem = "Finish this address to send".takeIf { field in recipients.unfinished },
            focus = rememberFocusOn(field, state.focus),
        )
        if (suggested.isNotEmpty()) {
            Dropdown(recipients.suggestions::dismiss, focusable = false) {
                suggested.forEach { person ->
                    SuggestedRecipient(person, person == keys.highlighted) { recipients.choose(field, person) }
                }
            }
        }
    }
}

@Composable
private fun SuggestedRecipient(
    person: MailSender,
    highlighted: Boolean,
    onSelect: () -> Unit,
) {
    PersonPickRow(
        person.shownName,
        person.address.takeIf { person.shownName != it },
        PickMark(highlighted, style = PickStyle.Card),
        onSelect,
        Modifier.keptInView(highlighted),
    ) { PersonAvatar(person.chipAvatar, AvatarTokens.menuSize) }
}

internal fun MailSender.recipient(): Recipient =
    Recipient(shownName, chipAvatar, if (name.isBlank()) address else "$name, $address")
