package com.otusfoss.mail.feature.contacts.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_cloud_off
import com.otusfoss.core.designsystem.resources.symbol_contacts
import com.otusfoss.core.designsystem.resources.symbol_person_add
import com.otusfoss.core.designsystem.resources.symbol_person_search
import com.otusfoss.core.designsystem.shared.feedback.components.EmptyState
import com.otusfoss.core.designsystem.shared.rows.components.LoadingRows
import com.otusfoss.mail.feature.contacts.presentation.ContactsState

/** The empty state for [state]'s list, or null when it has rows to show. */
internal fun emptyKind(
    state: ContactsState,
    nothingShown: Boolean,
    searching: Boolean,
): ContactsEmptyKind? {
    val snapshot = state.snapshot
    return when {
        !nothingShown -> null

        snapshot == null -> ContactsEmptyKind.Loading

        // A login that could not be reached says nothing about what its server offers, so this comes first.
        snapshot.failedLogins.isNotEmpty() && snapshot.cards.isEmpty() -> state.failedKind

        !snapshot.hasContacts -> ContactsEmptyKind.NoContacts

        searching -> ContactsEmptyKind.NoMatches

        else -> ContactsEmptyKind.Empty
    }
}

/** A failed load, or a load again while the user retries it. */
private val ContactsState.failedKind: ContactsEmptyKind
    get() = if (loading) ContactsEmptyKind.Loading else ContactsEmptyKind.Failed

/** One title and one next step, as every Otus empty state has. Loading holds the rows' place. */
@Composable
internal fun ContactsEmpty(
    kind: ContactsEmptyKind,
    onImport: (() -> Unit)?,
    onRetry: () -> Unit,
) {
    when (kind) {
        ContactsEmptyKind.Loading -> LoadingRows()
        ContactsEmptyKind.Failed -> FailedContacts(onRetry)
        ContactsEmptyKind.NoContacts -> UnavailableContacts()
        ContactsEmptyKind.Empty -> NoContacts(onImport)
        ContactsEmptyKind.NoMatches -> NoMatches()
    }
}

@Composable
private fun FailedContacts(onRetry: () -> Unit) {
    EmptyState(
        "Couldn’t load your contacts",
        "Check your connection, then try again.",
        Res.drawable.symbol_cloud_off,
        actionLabel = "Retry",
        onAction = onRetry,
    )
}

@Composable
private fun UnavailableContacts() {
    EmptyState(
        "Contacts aren’t available",
        "Your server doesn’t offer JMAP Contacts. Mail still suggests people you’ve written to.",
        Res.drawable.symbol_contacts,
    )
}

@Composable
private fun NoContacts(onImport: (() -> Unit)?) {
    EmptyState(
        "No contacts yet",
        null,
        Res.drawable.symbol_person_add,
        actionLabel = "Import a file".takeIf { onImport != null },
        onAction = onImport ?: {},
    )
}

@Composable
private fun NoMatches() {
    EmptyState("No matching people", "Try another name or address.", Res.drawable.symbol_person_search)
}
