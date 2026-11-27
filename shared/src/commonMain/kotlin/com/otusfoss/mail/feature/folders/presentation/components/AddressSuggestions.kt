package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.shared.input.elements.InputField
import com.otusfoss.core.designsystem.shared.input.elements.InputKind
import com.otusfoss.core.designsystem.shared.people.components.PersonAvatar
import com.otusfoss.core.designsystem.shared.selection.components.Dropdown
import com.otusfoss.core.designsystem.shared.selection.components.PersonPickRow
import com.otusfoss.core.designsystem.shared.selection.components.PickMark
import com.otusfoss.core.designsystem.shared.selection.components.PickStyle
import com.otusfoss.core.designsystem.theme.tokens.people.AvatarTokens
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import kotlinx.coroutines.delay

/**
 * An address condition's field, with the people [suggest] finds for its text in the same dropdown
 * Write suggests recipients in. The dropdown sits above the field when the keyboard leaves no room
 * below. While a new search runs, the last results stay, so the list does not flash.
 */
@Composable
internal fun AddressField(
    value: String,
    suggest: suspend (String) -> List<MailSender>,
    onChange: (String) -> Unit,
) {
    val query = value.trim()
    val searchable = query.length >= MIN_QUERY && !query.startsWith("@") && !query.endsWith("@")
    var people by remember { mutableStateOf(emptyList<MailSender>()) }
    var dismissed by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query) {
        dismissed = false
        if (!searchable) {
            people = emptyList()
            return@LaunchedEffect
        }
        delay(TYPING_PAUSE_MILLIS)
        people = suggest(query).filterNot { it.address.equals(query, ignoreCase = true) }
    }
    Box {
        InputField(
            "Address",
            value,
            onChange,
            placeholder = "name@example.org, @example.org, or billing@",
            kind = InputKind.Email,
        )
        if (searchable && people.isNotEmpty() && !dismissed && query != chosen) {
            Dropdown({ dismissed = true }, focusable = false) {
                people.forEach { person ->
                    PersonPickRow(
                        person.shownName,
                        person.address.takeIf { person.shownName != it },
                        PickMark(false, style = PickStyle.Card),
                        {
                            chosen = person.address
                            onChange(person.address)
                        },
                    ) { PersonAvatar(person.chipAvatar, AvatarTokens.menuSize) }
                }
            }
        }
    }
}

private const val MIN_QUERY = 2
private const val TYPING_PAUSE_MILLIS = 250L
