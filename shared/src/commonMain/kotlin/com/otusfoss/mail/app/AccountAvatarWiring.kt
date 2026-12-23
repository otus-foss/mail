package com.otusfoss.mail.app

import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.accounts.domain.ownAddresses
import com.otusfoss.core.accounts.presentation.AccountAvatars
import com.otusfoss.core.avatar.AvatarCacheConfig
import com.otusfoss.core.avatar.AvatarService
import com.otusfoss.core.avatar.AvatarStore
import com.otusfoss.core.avatar.HttpAvatarImageLoader
import com.otusfoss.core.avatar.JmapContactAvatarSource
import com.otusfoss.core.avatar.PublicSuffixDomainResolver
import com.otusfoss.core.avatar.ui.presentation.OwnAccount
import com.otusfoss.core.avatar.ui.presentation.OwnAvatarsState
import com.otusfoss.core.avatar.ui.presentation.toChipAvatarOr
import com.otusfoss.core.designsystem.shared.people.components.ChipAvatar
import com.otusfoss.core.jmap.JmapConnections

/** The avatars of senders and contacts, kept in [store], with a sender's site found by [domains]. */
internal fun avatarService(
    connections: JmapConnections,
    domains: PublicSuffixDomainResolver,
    store: AvatarStore,
): AvatarService {
    val images = HttpAvatarImageLoader()
    return AvatarService(
        JmapContactAvatarSource(connections, images),
        images,
        domains = domains,
        cacheConfig = AvatarCacheConfig(store = store),
    )
}

/** This account as the own-avatar editor knows it: its id, name, and own addresses. */
internal val ConnectedAccount.own: OwnAccount get() = OwnAccount(id, name, ownAddresses)

/** The avatars the account page shows, as [own] holds them; the generated ones until they load. */
internal class MailAccountAvatars(
    private val own: OwnAvatarsState,
) : AccountAvatars {
    override val error: String? get() = own.error

    override fun load(accounts: List<ConnectedAccount>) = own.load(accounts.map { it.own })

    override fun accountAvatar(account: ConnectedAccount): ChipAvatar =
        own.accountAvatar(account.own).toChipAvatarOr(account.name, account.username)

    override fun avatar(
        account: ConnectedAccount,
        email: String,
    ): ChipAvatar = own.avatar(account.own, email).toChipAvatarOr(account.name, email)
}
