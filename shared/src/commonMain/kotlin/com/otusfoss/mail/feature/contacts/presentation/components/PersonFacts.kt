package com.otusfoss.mail.feature.contacts.presentation.components

import com.otusfoss.mail.feature.contacts.domain.ContactBook
import com.otusfoss.mail.feature.contacts.domain.ContactCard
import com.otusfoss.mail.feature.contacts.domain.ContactPerson

/** What one person's page shows besides the header: their books, groups, and a refused change. */
internal class PersonFacts(
    val person: ContactPerson,
    val booksOf: (ContactCard) -> List<ContactBook>,
    val groups: List<ContactCard>,
    val saveElsewhere: ContactBook?,
    /** Whether the person's card holds the avatar of one of the user's own addresses. */
    val ownAvatar: Boolean = false,
    /** Whether the refused change is an edit that can be discarded. */
    val discardable: Boolean = false,
)
