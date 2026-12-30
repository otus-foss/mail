package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A header line of a draft that takes text. */
sealed interface HeaderField {
    data object Subject : HeaderField
}

/** A line of people a draft goes to. */
enum class RecipientField : HeaderField { To, Cc, Bcc }

/**
 * The header line the cursor goes to [next]; the page moves it there and clears this. The lines of
 * people are [open] while the user works on them, and fold into one once the cursor goes on to the
 * subject or the text.
 */
class HeaderFocus {
    var next by mutableStateOf<HeaderField?>(null)

    var open by mutableStateOf(false)
}
