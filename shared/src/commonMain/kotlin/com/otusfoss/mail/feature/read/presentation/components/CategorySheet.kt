package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.mail.core.categories.domain.MailCategory
import com.otusfoss.mail.core.categories.presentation.description
import com.otusfoss.mail.core.categories.presentation.explanation
import com.otusfoss.mail.core.categories.presentation.label
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.feature.read.presentation.ReadCategories

/**
 * Where mail from [sender] goes, [row]'s unless given: Automatic, the classifier's choice, or one of the shown
 * categories, which then holds all of it. A saved choice of a category the user later hid stays
 * listed, so the check still shows it. The note under the choices says why the Inbox shows [row]
 * where it does. A choice applies at once and moves the check.
 */
@Composable
fun CategorySheet(
    row: MailMessage,
    categories: ReadCategories,
    sender: MailSender = row.sender,
    onDismiss: () -> Unit,
) {
    val settings = categories.settings()
    val address = sender.address
    val chosen = settings.senderChoice(address)
    val choices =
        listOf(CategoryChoice(null)) +
            MailCategory.entries
                .filter { settings.shows(it) || it == chosen }
                .map(::CategoryChoice)
    ChoiceSheet(
        "Mail from ${sender.shownName}",
        ChoiceOptions(choices, CategoryChoice(chosen), default = CategoryChoice(null)),
        row = { ChoiceRow(it.label, it.detail) },
        onSelect = { categories.choose(address, it.category) },
        onDismiss = onDismiss,
        footnote = settings.placement(row.sender.address, row.category).explanation(),
    )
}

/** One choice of the sheet; a null [category] lets Mail decide. */
private data class CategoryChoice(
    val category: MailCategory?,
) {
    val label: String
        get() = category?.label ?: "Automatic"

    val detail: String
        get() = category?.description ?: "Mail sorts each message on this device"
}
