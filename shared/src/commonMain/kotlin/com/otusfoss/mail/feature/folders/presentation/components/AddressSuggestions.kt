package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import com.otusfoss.core.designsystem.shared.input.elements.InputField
import com.otusfoss.core.designsystem.shared.input.elements.InputKind
import com.otusfoss.core.designsystem.shared.people.components.PersonAvatar
import com.otusfoss.core.designsystem.shared.selection.components.DropdownPanel
import com.otusfoss.core.designsystem.shared.selection.components.PersonPickRow
import com.otusfoss.core.designsystem.shared.selection.components.PickMark
import com.otusfoss.core.designsystem.shared.selection.components.PickStyle
import com.otusfoss.core.designsystem.theme.tokens.layout.PanelTokens
import com.otusfoss.core.designsystem.theme.tokens.people.AvatarTokens
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import kotlinx.coroutines.delay

/**
 * Finds people for a typed address and hands them over twice: first with the avatars the device
 * has, then with the ones the network gives.
 */
typealias PeopleLookup = suspend (query: String, show: (List<MailSender>) -> Unit) -> Unit

/**
 * An address condition's field, with the people [suggest] finds for its text in the box Write's
 * dropdown uses. The box is pinned right above the field, inside the sheet, so the keyboard below
 * never hides it and it never covers the field; it takes no room, so nothing moves. It shows
 * while the field has focus. While a new search runs, the last results stay, so it does not flash.
 */
@Composable
internal fun AddressField(
    value: String,
    suggest: PeopleLookup,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit,
) {
    val query = value.trim()
    val searchable = query.length >= MIN_QUERY && !query.startsWith("@") && !query.endsWith("@")
    var people by remember { mutableStateOf(emptyList<MailSender>()) }
    var focused by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query) {
        if (!searchable) {
            people = emptyList()
            return@LaunchedEffect
        }
        delay(TYPING_PAUSE_MILLIS)
        suggest(query) { found ->
            people =
                found.filterNot { it.address.equals(query, ignoreCase = true) }.take(MAX_SHOWN)
        }
    }
    val gap = PanelTokens.cutoutGap
    val shown = people.takeIf { focused && searchable && query != chosen }.orEmpty()
    Box {
        InputField(
            "Address",
            value,
            onChange,
            modifier.onFocusChanged { focused = it.hasFocus },
            placeholder = "name@example.org, @example.org, or billing@",
            kind = InputKind.Email,
        )
        if (shown.isNotEmpty()) {
            DropdownPanel(Modifier.zIndex(1f).pinnedAbove(gap)) {
                shown.forEach { person ->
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

/** Lays the box out at its own height with its bottom [gap] above this spot, taking no room. */
private fun Modifier.pinnedAbove(gap: Dp): Modifier =
    layout { measurable, constraints ->
        val box = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        layout(constraints.maxWidth, 0) { box.place(0, -box.height - gap.roundToPx()) }
    }

private const val MIN_QUERY = 2

/** As many people as fit in the space above the field, where the kind chips are. */
private const val MAX_SHOWN = 4
private const val TYPING_PAUSE_MILLIS = 250L
