package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.otusfoss.core.accounts.domain.ownAddresses
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.feature.inbox.presentation.RowDates
import com.otusfoss.mail.feature.inbox.presentation.RowLook
import com.otusfoss.mail.feature.read.presentation.messageFolders

/** The Mail list settings and every account's sign-in and sending addresses and their avatars, for the rows. */
@Composable
internal fun rememberRowLook(states: MailStates): RowLook {
    val layout = states.behavior.behavior.list.layout
    val accounts = states.accounts.accounts
    LaunchedEffect(accounts) { states.ownAvatars.load(accounts.map { it.own }) }
    val avatars =
        accounts
            .flatMap { account ->
                account.ownAddresses.mapNotNull { email ->
                    states.ownAvatars.avatar(account.own, email)?.let { (account.id to EmailAddressKey(email)) to it }
                }
            }.toMap()
    val folders = states.folders.all.accounts
    val findDates = states.behavior.behavior.read.findDates
    return remember(layout, accounts, avatars, folders, states.trackForwards, findDates) {
        val junk =
            folders.associate { account ->
                account.accountId to
                    account.folders
                        .filter { it.role == MailboxRole.Junk }
                        .map { it.id }
                        .toSet()
            }
        val own = OwnAddresses(accounts.associate { it.id to it.ownAddresses })
        RowLook(
            layout,
            own,
            avatars,
            junk,
            states.trackForwards,
            states::cachedShipment,
            findings = states.list.findings,
            codeEnds = states.codeEnds,
            dates =
                RowDates(
                    states.dateEvents,
                    states.moveToasts.toasts,
                    folders.associate { account ->
                        account.accountId to account.messageFolders { null }.associateBy { it.id }
                    },
                    findDates,
                ),
        )
    }
}
