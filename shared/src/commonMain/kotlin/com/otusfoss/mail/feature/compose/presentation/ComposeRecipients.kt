package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.AddressBook
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.isAddress
import com.otusfoss.mail.core.messages.domain.parseRecipients
import com.otusfoss.mail.core.messages.domain.recipientText
import com.otusfoss.mail.core.messages.presentation.empty
import kotlinx.coroutines.CoroutineScope

/**
 * The address each recipient line is typing, before it becomes a chip, and the people
 * [addressBook] suggests for it. [people] and [change] read and replace a line's chips in the
 * draft of [accountId]. [focus] takes the cursor to a line whose text needs the user. [restored] is
 * the text the lines start with, in field order, such as after Undo of a discard.
 */
class ComposeRecipients(
    addressBook: AddressBook,
    scope: CoroutineScope,
    private val focus: HeaderFocus,
    accountId: () -> String,
    private val people: (RecipientField) -> List<MailSender>,
    private val change: (RecipientField, List<MailSender>) -> Unit,
    restored: List<String> = emptyList(),
) {
    var typed by mutableStateOf(RecipientField.entries.associateWith { restored.getOrNull(it.ordinal).orEmpty() })
        private set

    private var left by mutableStateOf(RecipientField.entries.filter { typed.getValue(it).isNotBlank() }.toSet())

    /** The lines the user left with text that is not an address, which would not get the message. */
    val unfinished: Set<RecipientField> get() = left.filter { typed.getValue(it).isNotBlank() }.toSet()

    val suggestions = RecipientSuggestions(addressBook, scope, accountId)

    /** Takes the line's new text; a comma or semicolon at its end makes chips of what came before. */
    fun type(
        field: RecipientField,
        text: String,
    ) {
        write(field, text)
        if (text.lastOrNull() in SEPARATORS) return makeChips(field)
        suggestions.suggest(field, text, people(field))
        // Handing back the same chips saves the draft, so a whole address is kept while the line has focus.
        if (text.typedPeople().first.isNotEmpty()) change(field, people(field))
    }

    /**
     * Makes chips of the addresses typed in the line, as when the user leaves it, and closes its
     * suggestions; text that is not an address stays to fix and makes the line [unfinished].
     */
    fun commit(field: RecipientField) {
        makeChips(field)
        left += field
    }

    private fun makeChips(field: RecipientField) {
        if (suggestions.people(field).isNotEmpty()) suggestions.dismiss()
        val (valid, invalid) = typed.getValue(field).typedPeople()
        if (valid.isEmpty()) return
        add(field, valid)
        write(field, invalid.recipientText())
    }

    /**
     * Commits every line, so Send sees what was typed but not yet a chip. False when a line keeps
     * text that is not an address, which would not get the message; the cursor goes there.
     */
    fun finish(): Boolean {
        RecipientField.entries.forEach(::commit)
        focus.next = RecipientField.entries.firstOrNull { typed.getValue(it).isNotBlank() } ?: return true
        return false
    }

    fun choose(
        field: RecipientField,
        person: MailSender,
    ) = add(field, listOf(person))

    /**
     * Takes the chip at [index] back into the line's text to edit it, with the cursor. What was typed
     * there becomes chips first; text that is not an address stays in front of it.
     */
    fun edit(
        field: RecipientField,
        index: Int,
    ) {
        commit(field)
        val line = people(field)
        val person = line.getOrNull(index) ?: return
        change(field, line - person)
        write(
            field,
            listOf(typed.getValue(field), person.recipientText()).filter(String::isNotBlank).joinToString(", "),
        )
        focus.next = field
    }

    fun removeLast(field: RecipientField) = change(field, people(field).dropLast(1))

    /** Empties the line, chips and text, as when it is hidden. */
    fun clear(field: RecipientField) {
        change(field, emptyList())
        write(field, "")
    }

    private fun add(
        field: RecipientField,
        found: List<MailSender>,
    ) {
        change(field, people(field).plusPeople(found))
        write(field, "")
        suggestions.dismiss()
    }

    /** Puts [text] into the line, which counts as being typed in again. */
    private fun write(
        field: RecipientField,
        text: String,
    ) {
        typed += field to text
        left -= field
    }

    private companion object {
        val SEPARATORS = setOf(',', ';')
    }
}

/** What each line would keep as text once it is left, in field order. */
internal fun ComposeRecipients.leftoverText(): List<String> =
    typed.values.map { it.typedPeople().second.recipientText() }

/** This draft with the addresses still typed in [lines], so a save keeps a chip taken back to edit. */
internal fun Draft.withTyped(lines: ComposeRecipients): Draft =
    lines.typed.entries.fold(this) { whole, (field, text) ->
        whole.withRecipients(field, whole.recipients(field).plusPeople(text.typedPeople().first))
    }

/** The people this typed text names, and what of it is not an address. */
private fun String.typedPeople(): Pair<List<MailSender>, List<MailSender>> =
    parseRecipients(this).partition { isAddress(it.address) }

private fun List<MailSender>.plusPeople(more: List<MailSender>): List<MailSender> =
    (this + more).distinctBy { EmailAddressKey(it.address) }

internal fun Draft.recipients(field: RecipientField): List<MailSender> =
    when (field) {
        RecipientField.To -> to
        RecipientField.Cc -> cc
        RecipientField.Bcc -> bcc
    }

internal fun Draft.withRecipients(
    field: RecipientField,
    people: List<MailSender>,
): Draft =
    when (field) {
        RecipientField.To -> copy(to = people)
        RecipientField.Cc -> copy(cc = people)
        RecipientField.Bcc -> copy(bcc = people)
    }

/** Every recipient once, in line order, for the bar's context. */
val Draft.recipients: List<MailSender>
    get() = to.plusPeople(cc + bcc)
