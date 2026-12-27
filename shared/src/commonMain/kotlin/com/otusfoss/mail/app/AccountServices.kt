package com.otusfoss.mail.app

import com.otusfoss.core.accounts.data.JmapAccountRepository
import com.otusfoss.core.accounts.data.OAuthSignIns
import com.otusfoss.core.accounts.data.SignInClient
import com.otusfoss.core.accounts.domain.AccountRepository
import com.otusfoss.core.accounts.domain.ProviderSignIns
import com.otusfoss.core.accounts.domain.SignInBrowser
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.LoginLifecycle
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.core.jmap.oauth.OAuthClient
import com.otusfoss.core.storage.StringMapStore

/**
 * What a platform needs to sign in with a provider: how Mail introduces itself as [client], the
 * device's [browser], and a protected [store] for the sign-in that waits for it.
 */
class BrowserSignIn(
    internal val client: SignInClient,
    internal val browser: SignInBrowser,
    internal val store: StringMapStore,
)

/**
 * The saved accounts, and how one is added: with a password, or through [signIns] where the
 * platform has a [BrowserSignIn]. Each of the lifecycles follows every login saved or removed.
 */
internal class AccountServices(
    client: JmapClient,
    connections: JmapConnections,
    logins: LoginStore,
    lifecycles: List<LoginLifecycle>,
    signIn: BrowserSignIn?,
    removals: StringMapStore,
) {
    private val jmap =
        JmapAccountRepository(client, connections, logins, MailAccountService, lifecycles, removals = removals)
    val repository: AccountRepository get() = jmap
    val signIns: ProviderSignIns? =
        signIn?.let { OAuthSignIns(it.client, OAuthClient(client), jmap, logins, it.store, it.browser) }
}
