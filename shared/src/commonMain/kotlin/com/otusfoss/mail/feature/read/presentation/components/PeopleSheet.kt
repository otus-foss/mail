package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.contacts.components.ContactRow
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.rows.elements.RowCaption
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import com.otusfoss.mail.feature.read.domain.Participant
import com.otusfoss.mail.feature.read.domain.ParticipantRole

/**
 * Everyone a conversation names besides the user, under who wrote, who it went to, and who was
 * copied, so a long Cc list stays easy to scan. Tapping a person opens [onPick], where they can be
 * saved to contacts or opened.
 */
@Composable
internal fun PeopleSheet(
    people: List<Participant>,
    onPick: (MailSender) -> Unit,
    onDismiss: () -> Unit,
) {
    SheetFrame("People", onDismiss) {
        // A long Cc list can name hundreds of people, so only the rows on screen are composed.
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f, fill = false).sheetRowInset(),
            contentPadding = PaddingValues(bottom = SheetTokens.inset),
        ) {
            people.groupBy { it.role }.forEach { (role, group) ->
                item(role) { RowCaption(role.title) }
                // A lazy list's key must fit in a Bundle on Android, so the value class is unwrapped.
                items(group, key = { EmailAddressKey(it.person.address).value }) { participant ->
                    val person = participant.person
                    val name = person.shownName
                    ContactRow(name, person.address, chipAvatar(null, name, person.address), { onPick(person) })
                }
            }
        }
    }
}

private val ParticipantRole.title: String
    get() =
        when (this) {
            ParticipantRole.Sender -> "Wrote"
            ParticipantRole.Recipient -> "To"
            ParticipantRole.Copied -> "Cc"
        }
