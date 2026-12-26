package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.AddressBook
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.text.TYPING_PAUSE_MILLIS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The people [addressBook] suggests for the line of [accountId]'s draft being typed in, once the typing pauses. */
class RecipientSuggestions(
    private val addressBook: AddressBook,
    private val scope: CoroutineScope,
    private val accountId: () -> String,
) {
    private var shown by mutableStateOf(emptyMap<RecipientField, List<MailSender>>())

    private var lookup: Job? = null

    /** The people suggested for [field]; empty while another line is being typed in. */
    fun people(field: RecipientField): List<MailSender> = shown[field].orEmpty()

    /** Looks up who [text] in [field] may mean, leaving out those already on the line. */
    fun suggest(
        field: RecipientField,
        text: String,
        onLine: List<MailSender>,
    ) {
        lookup?.cancel()
        lookup =
            scope.launch {
                delay(TYPING_PAUSE_MILLIS)
                val taken = onLine.map { EmailAddressKey(it.address) }.toSet()
                val found =
                    addressBook.suggestions(accountId(), text).filterNot { EmailAddressKey(it.address) in taken }
                shown = mapOf(field to found)
                shown = mapOf(field to addressBook.withAvatars(found))
            }
    }

    fun dismiss() {
        lookup?.cancel()
        shown = emptyMap()
    }
}
