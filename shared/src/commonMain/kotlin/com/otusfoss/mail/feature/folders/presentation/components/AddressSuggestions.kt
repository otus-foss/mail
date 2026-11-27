package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.shared.people.components.PersonAvatar
import com.otusfoss.core.designsystem.shared.selection.components.PersonPickRow
import com.otusfoss.core.designsystem.shared.selection.components.PickMark
import com.otusfoss.core.designsystem.shared.selection.components.PickStyle
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.core.designsystem.theme.tokens.people.AvatarTokens
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import kotlinx.coroutines.delay

/**
 * The people [suggest] finds for [typed] while it is an address condition's text, asked once
 * typing pauses. A domain (`@example.org`) or a name at any domain (`billing@`) asks nobody.
 */
@Composable
internal fun rememberAddressSuggestions(
    typed: String,
    active: Boolean,
    suggest: suspend (String) -> List<MailSender>,
): List<MailSender> {
    var people by remember { mutableStateOf(emptyList<MailSender>()) }
    val query = typed.trim()
    LaunchedEffect(query, active) {
        people = emptyList()
        if (!active || query.length < MIN_QUERY || query.startsWith("@") || query.endsWith("@")) return@LaunchedEffect
        delay(TYPING_PAUSE_MILLIS)
        people = suggest(query).filterNot { it.address.equals(query, ignoreCase = true) }.take(MAX_SHOWN)
    }
    return people
}

/**
 * [people] in Write's suggestion rows, best match last, so it sits right above the field. They
 * show in place of the kind chips, since the sheet stays behind the keyboard.
 */
@Composable
internal fun AddressSuggestionRows(
    people: List<MailSender>,
    onChoose: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SheetTokens.rowPadding)) {
        people.asReversed().forEach { person ->
            PersonPickRow(
                person.shownName,
                person.address.takeIf { person.shownName != it },
                PickMark(false, style = PickStyle.Card),
                { onChoose(person.address) },
            ) { PersonAvatar(person.chipAvatar, AvatarTokens.menuSize) }
        }
    }
}

private const val MIN_QUERY = 2
private const val MAX_SHOWN = 4
private const val TYPING_PAUSE_MILLIS = 250L
