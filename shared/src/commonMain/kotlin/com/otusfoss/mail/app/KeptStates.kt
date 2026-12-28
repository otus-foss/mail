package com.otusfoss.mail.app

import com.otusfoss.core.accounts.data.LoginOfferedAccounts
import com.otusfoss.core.accounts.presentation.AccountsState
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.feature.compose.presentation.ComposeAccount
import com.otusfoss.mail.feature.compose.presentation.SignaturesState
import com.otusfoss.mail.feature.contacts.presentation.ContactSync
import com.otusfoss.mail.feature.updates.domain.InstalledBuild
import com.otusfoss.mail.feature.updates.domain.ReleaseChannel
import com.otusfoss.mail.feature.updates.presentation.NightlyUpdateState

/**
 * What a recreated screen, as after a rotation, shares with the one before it, whose saves, Undo,
 * sign-in, account removal, or download may still run. One per [MailServices].
 */
internal class KeptStates(
    private val services: MailServices,
) {
    val templates by lazy { TemplatesState(services.stores.templates) }

    /** One queue and lock, so an earlier screen's save cannot drop a later change. */
    val contactSync by lazy { ContactSync(services.contacts, services.stores.contacts, services.work) }

    private var composeAccounts: () -> List<ComposeAccount> = { emptyList() }
    private val signatureState by lazy {
        SignaturesState(services.drafts, services.identities, services.pickers.signatureImages, services.work) {
            composeAccounts()
        }
    }

    /** Every address's signature, listed for the [accounts] of the screen that asks. */
    fun signatures(accounts: () -> List<ComposeAccount>): SignaturesState {
        composeAccounts = accounts
        return signatureState
    }

    private var accountsChanged: () -> Unit = {}
    private val accountsState =
        lazy {
            val offered = services.host.calendarLogins?.let(::LoginOfferedAccounts)
            AccountsState(services.accounts, services.work, services.signIns, offered) { accountsChanged() }
        }

    /**
     * The accounts, whose sign-in or confirmed removal goes on though the screen goes. [onChange]
     * reloads the screen that asks. A screen that takes over reads the saved accounts again.
     */
    fun accounts(onChange: () -> Unit): AccountsState {
        accountsChanged = onChange
        if (accountsState.isInitialized()) accountsState.value.reload()
        return accountsState.value
    }

    private var nightly: NightlyUpdateState? = null

    /** The newer nightly of [build], whose download goes on though the screen goes; null where none installs. */
    fun nightly(build: InstalledBuild?): NightlyUpdateState? {
        val installed = build?.takeIf { it.channel == ReleaseChannel.Nightly } ?: return null
        if (nightly == null) {
            nightly =
                services.nightly.installer?.let {
                    NightlyUpdateState(services.nightly.feed, installed.versionCode, it)
                }
        }
        return nightly
    }
}
