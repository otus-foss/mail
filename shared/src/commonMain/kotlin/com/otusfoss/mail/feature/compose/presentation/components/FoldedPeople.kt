package com.otusfoss.mail.feature.compose.presentation.components

import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.presentation.components.firstName
import com.otusfoss.mail.feature.compose.presentation.recipients

/** Everyone a draft goes to in one line: the [names] others see, and [hidden], such as "1 in Bcc". */
internal class FoldedPeople(
    val names: String,
    val hidden: String?,
)

/** The people of this draft as one line, or null while To and Cc name nobody. */
internal fun Draft.foldedPeople(): FoldedPeople? {
    val seen = copy(bcc = emptyList()).recipients
    val hidden = recipients.size - seen.size
    val names =
        when (seen.size) {
            0 -> return null
            1 -> seen.single().shownName
            2 -> seen.joinToString(" and ") { it.firstName }
            else -> "${seen[0].firstName}, ${seen[1].firstName} and ${others(seen.size - 2)}"
        }
    return FoldedPeople(names, "$hidden in Bcc".takeIf { hidden > 0 })
}

private fun others(count: Int): String = if (count == 1) "1 other" else "$count others"
