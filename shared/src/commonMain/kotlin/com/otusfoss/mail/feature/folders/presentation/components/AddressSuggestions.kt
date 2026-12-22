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
import com.otusfoss.mail.feature.folders.domain.AddressMatch
import com.otusfoss.mail.feature.folders.domain.RuleCondition
import com.otusfoss.mail.feature.folders.presentation.anyoneAt
import com.otusfoss.mail.feature.folders.presentation.chipText
import com.otusfoss.mail.feature.folders.presentation.suggestedDomain
import kotlinx.coroutines.delay
import com.otusfoss.mail.feature.folders.domain.AddressField as RuleField

/**
 * Finds people for a typed address and hands them over twice: first with the avatars the device
 * has, then with the ones the network gives.
 */
typealias PeopleLookup = suspend (query: String, show: (List<MailSender>) -> Unit) -> Unit

/**
 * An address condition's field, with the people [suggest] finds for its text, and everyone at their
 * domain, in the box Write's dropdown uses. The box is pinned right above the field, inside the
 * sheet, so the keyboard below never hides it and it never covers the field; it takes no room, so
 * nothing moves. It shows while the field has focus. While a new search runs, the last results stay,
 * so it does not flash.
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
    var found by remember { mutableStateOf(emptyList<MailSender>()) }
    var focused by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query) {
        if (!searchable) {
            found = emptyList()
            return@LaunchedEffect
        }
        delay(TYPING_PAUSE_MILLIS)
        suggest(query) { found = it }
    }
    val gap = PanelTokens.cutoutGap
    val people = found.filterNot { it.address.equals(query, ignoreCase = true) }.take(MAX_PEOPLE)
    val domain = suggestedDomain(query, found)
    val offers = searchable && query != chosen && (people.isNotEmpty() || domain != null)
    val choose = { address: String ->
        chosen = address
        onChange(address)
    }
    Box {
        InputField(
            "Address",
            value,
            onChange,
            modifier.onFocusChanged { focused = it.hasFocus },
            placeholder = "name@example.org, @example.org, or billing@",
            kind = InputKind.Email,
        )
        if (focused && offers) {
            DropdownPanel(Modifier.zIndex(1f).pinnedAbove(gap)) {
                people.forEach { person ->
                    PersonPickRow(
                        person.shownName,
                        person.address.takeIf { person.shownName != it },
                        PickMark(false, style = PickStyle.Card),
                        { choose(person.address) },
                    ) { PersonAvatar(person.chipAvatar, AvatarTokens.menuSize) }
                }
                domain?.let { DomainRow(it) { choose("@$it") } }
            }
        }
    }
}

/** Everyone at [domain], with the avatar its chip gets in the rule. */
@Composable
private fun DomainRow(
    domain: String,
    onClick: () -> Unit,
) {
    val condition = RuleCondition.Address(RuleField.From, AddressMatch.Domain(domain))
    PersonPickRow(anyoneAt(domain), null, PickMark(false, style = PickStyle.Card), onClick) {
        condition
            .chipText()
            .chipLine()
            .avatar
            ?.let { PersonAvatar(it, AvatarTokens.menuSize) }
    }
}

/** Lays the box out at its own height with its bottom [gap] above this spot, taking no room. */
private fun Modifier.pinnedAbove(gap: Dp): Modifier =
    layout { measurable, constraints ->
        val box = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        layout(constraints.maxWidth, 0) { box.place(0, -box.height - gap.roundToPx()) }
    }

private const val MIN_QUERY = 2

/** With the domain's row, as many as fit in the space above the field, where the kind chips are. */
private const val MAX_PEOPLE = 3
private const val TYPING_PAUSE_MILLIS = 250L
