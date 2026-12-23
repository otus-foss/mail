package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.mail.core.messages.domain.OwnAddress
import com.otusfoss.mail.core.messages.domain.SenderKey
import com.otusfoss.mail.core.messages.presentation.avatar
import com.otusfoss.mail.feature.inbox.domain.InboxFilters

/** Whether [person]'s mail is kept: one of their addresses is among the chosen senders. */
fun InboxFilters.hasSender(person: FilterPerson): Boolean = from.any { it.overlaps(person.key) }

/** These filters with [person] picked or not; picking replaces a chosen sender that shares an address. */
fun InboxFilters.withSender(
    person: FilterPerson,
    on: Boolean,
): InboxFilters {
    val others = from.filterNot { it.overlaps(person.key) }.toSet()
    return copy(from = if (on) others + person.key else others)
}

/** Whether mail to [person] is kept: their own address in Sent to, or any of their addresses in To. */
fun InboxFilters.hasRecipient(person: FilterPerson): Boolean =
    person.own?.let { own -> sentTo.any { it.sameAs(own) } }
        ?: person.addresses.any { address -> to.any { it.equals(address, ignoreCase = true) } }

/** These filters with mail to [person] kept or not, at every address they use. */
fun InboxFilters.withRecipient(
    person: FilterPerson,
    on: Boolean,
): InboxFilters {
    val own = person.own
    if (own != null) {
        val others = sentTo.filterNot { it.sameAs(own) }.toSet()
        return copy(sentTo = if (on) others + own else others)
    }
    val others = to.filterNot { address -> person.addresses.any { it.equals(address, ignoreCase = true) } }.toSet()
    return copy(to = if (on) others + person.addresses else others)
}

/**
 * The person [text] names when it is one address: the listed person who uses it, so a merged
 * sender or one of the user's own addresses is picked as the list would pick it, or else a person
 * with only that address. Null when [text] is not an address.
 */
fun List<FilterPerson>.typed(text: String): FilterPerson? {
    val address = text.trim()
    if ('@' !in address || address.any { it.isWhitespace() || it in ",;" }) return null
    return firstOrNull { person -> person.addresses.any { it.equals(address, ignoreCase = true) } }
        ?: FilterPerson("", listOf(address))
}

/**
 * Picks who the text still in the field names out of the [people] listed for it, with [onPick], and
 * empties the field: a typed address, or the one person a name matches. False, with the matches
 * listed again, when the name fits nobody or several people.
 */
internal fun FilterPeopleSearch.pickTyped(
    people: List<FilterPerson>,
    onPick: (FilterPerson) -> Unit,
): Boolean {
    if (text.isBlank()) return true
    val person = people.typed(text) ?: people.singleOrNull()
    if (person == null) {
        search(text)
    } else {
        onPick(person)
        clear()
    }
    return person != null
}

/** The listed person a chosen sender stands for, to show their avatar; null when none is listed. */
fun List<FilterPerson>.personOf(key: SenderKey): FilterPerson? = firstOrNull { it.key.overlaps(key) }

private fun SenderKey.overlaps(other: SenderKey): Boolean =
    addresses.any { address -> other.addresses.any { it.equals(address, ignoreCase = true) } }

/** The same address of the same login; a saved filter may spell it in another case. */
private fun OwnAddress.sameAs(other: OwnAddress): Boolean =
    accountId == other.accountId && address.equals(other.address, ignoreCase = true)
