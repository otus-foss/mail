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
import com.otusfoss.mail.core.text.TYPING_PAUSE_MILLIS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The address each recipient line is typing, before it becomes a chip, and the people
 * [addressBook] suggests for it. [people] and [change] read and replace a line's chips in the
 * draft of [accountId]. [focus] takes the cursor to a line whose text needs the user.
 */
class ComposeRecipients(
    private val addressBook: AddressBook,
    private val scope: CoroutineScope,
    private val focus: HeaderFocus,
    private val accountId: () -> String,
    private val people: (RecipientField) -> List<MailSender>,
    private val change: (RecipientField, List<MailSender>) -> Unit,
) {
    var typed by mutableStateOf(RecipientField.entries.associateWith { "" })
        private set

    /** The line being typed in and the people suggested for its text; empty without suggestions. */
    var suggestions by mutableStateOf(Suggestions())
        private set

    private var lookup: Job? = null

    /** Takes the line's new text; a comma or semicolon at its end makes chips of what came before. */
    fun type(
        field: RecipientField,
        text: String,
    ) {
        typed += field to text
        if (text.lastOrNull() in SEPARATORS) commit(field) else suggest(field, text)
    }

    /**
     * Makes chips of the addresses typed in the line, as when the user leaves it, and closes its
     * suggestions; text that is not an address stays to fix.
     */
    fun commit(field: RecipientField) {
        if (suggestions.field == field) dismissSuggestions()
        val (valid, invalid) = typed.getValue(field).typedPeople()
        if (valid.isEmpty()) return
        add(field, valid)
        typed += field to invalid.recipientText()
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
        typed += field to
            listOf(typed.getValue(field), person.recipientText()).filter(String::isNotBlank).joinToString(", ")
        focus.next = field
    }

    fun removeLast(field: RecipientField) = change(field, people(field).dropLast(1))

    /** Empties the line, chips and text, as when it is hidden. */
    fun clear(field: RecipientField) {
        change(field, emptyList())
        typed += field to ""
    }

    fun dismissSuggestions() {
        lookup?.cancel()
        suggestions = Suggestions()
    }

    private fun add(
        field: RecipientField,
        found: List<MailSender>,
    ) {
        change(field, people(field).plusPeople(found))
        typed += field to ""
        dismissSuggestions()
    }

    private fun suggest(
        field: RecipientField,
        text: String,
    ) {
        lookup?.cancel()
        lookup =
            scope.launch {
                delay(TYPING_PAUSE_MILLIS)
                val taken = people(field).map { EmailAddressKey(it.address) }.toSet()
                val found =
                    addressBook
                        .suggestions(
                            accountId(),
                            text,
                        ).filterNot { EmailAddressKey(it.address) in taken }
                suggestions = Suggestions(field, found)
                suggestions = Suggestions(field, addressBook.withAvatars(found))
            }
    }

    /** People [addressBook] suggests for the text of [field]. */
    data class Suggestions(
        val field: RecipientField? = null,
        val people: List<MailSender> = emptyList(),
    )

    private companion object {
        val SEPARATORS = setOf(',', ';')
    }
}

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
