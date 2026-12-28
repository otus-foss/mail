package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.people.components.PersonAvatar
import com.otusfoss.core.designsystem.shared.rows.elements.Caption
import com.otusfoss.core.designsystem.shared.rows.elements.listCaptionInset
import com.otusfoss.core.designsystem.shared.selection.components.Dropdown
import com.otusfoss.core.designsystem.shared.selection.components.PersonPickRow
import com.otusfoss.core.designsystem.shared.selection.components.PickMark
import com.otusfoss.core.designsystem.shared.selection.components.PickStyle
import com.otusfoss.core.designsystem.shared.selection.components.PickerSearch
import com.otusfoss.core.designsystem.theme.tokens.overlays.MenuTokens
import com.otusfoss.core.designsystem.theme.tokens.people.AvatarTokens
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import com.otusfoss.mail.core.text.accountLabel
import com.otusfoss.mail.feature.compose.presentation.ComposeAccount

/**
 * The addresses a message can be sent from, under the Send-from pill: the [recent] ones first,
 * then the rest by account; an address two accounts list is under each of them only. Once there are
 * [SEARCH_THRESHOLD] or more, a search field above the scrolling list filters them. Choosing one
 * runs [onSelect] and closes the list.
 */
@Composable
internal fun FromDropdown(
    identities: List<SendIdentity>,
    accounts: List<ComposeAccount>,
    recent: List<String>,
    selected: MailSender?,
    onSelect: (SendIdentity) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val shown = identities.filter { it.matches(query) }
    // Recent names no account, so an address two of them list shows under each one instead.
    val recentShown =
        recent.mapNotNull { address ->
            shown
                .filter { it.sender.address.equals(address, ignoreCase = true) }
                .takeIf { listed -> listed.distinctBy { it.accountId }.size == 1 }
                ?.first()
        }
    val choose = { identity: SendIdentity ->
        onDismiss()
        onSelect(identity)
    }
    Dropdown(
        onDismiss,
        header =
            if (identities.size >= SEARCH_THRESHOLD) {
                {
                    PickerSearch(
                        query,
                        { query = it },
                        "Search ${identities.size} addresses",
                        Modifier.padding(MenuTokens.inset),
                    )
                }
            } else {
                null
            },
    ) {
        IdentitySection("Recent", recentShown, selected, choose)
        accounts.forEach { account ->
            IdentitySection(
                accountLabel(listOf(account.name), accounts.size),
                shown.filter { it.accountId == account.id } - recentShown.toSet(),
                selected,
                choose,
                // With one account, a gap parts its addresses from Recent instead of its name.
                gapBefore = recentShown.isNotEmpty(),
            )
        }
    }
}

@Composable
private fun IdentitySection(
    title: String?,
    identities: List<SendIdentity>,
    selected: MailSender?,
    onSelect: (SendIdentity) -> Unit,
    gapBefore: Boolean = false,
) {
    if (identities.isEmpty()) return
    when {
        title != null -> Caption(title, Modifier.listCaptionInset())
        gapBefore -> Spacer(Modifier.height(MenuTokens.inset))
    }
    identities.forEach { identity ->
        val sender = identity.sender
        val named = sender.name.isNotBlank() && sender.name != sender.address
        PersonPickRow(
            if (named) sender.name else sender.address,
            sender.address.takeIf { named },
            PickMark(
                selected != null && sender.accountKey == selected.accountKey &&
                    sender.address.equals(selected.address, ignoreCase = true),
                style = PickStyle.Card,
            ),
            { onSelect(identity) },
        ) { PersonAvatar(sender.chipAvatar, AvatarTokens.menuSize) }
    }
}

private fun SendIdentity.matches(query: String): Boolean =
    query.isBlank() || listOf(sender.address, sender.name).any { it.contains(query.trim(), ignoreCase = true) }

private const val SEARCH_THRESHOLD = 8
