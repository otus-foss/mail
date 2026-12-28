package com.otusfoss.mail.app

import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.accounts.domain.ownAddresses
import com.otusfoss.core.accounts.presentation.AccountAvatars
import com.otusfoss.core.avatar.AvatarCacheConfig
import com.otusfoss.core.avatar.AvatarOptions
import com.otusfoss.core.avatar.AvatarService
import com.otusfoss.core.avatar.AvatarStore
import com.otusfoss.core.avatar.HttpAvatarImageLoader
import com.otusfoss.core.avatar.JmapContactAvatarSource
import com.otusfoss.core.avatar.JmapOwnAvatars
import com.otusfoss.core.avatar.PublicSuffixDomainResolver
import com.otusfoss.core.avatar.toShared
import com.otusfoss.core.avatar.ui.presentation.OwnAccount
import com.otusfoss.core.avatar.ui.presentation.OwnAvatarsState
import com.otusfoss.core.avatar.ui.presentation.kind
import com.otusfoss.core.avatar.ui.presentation.toChipAvatarOr
import com.otusfoss.core.designsystem.shared.people.components.ChipAvatar
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.contacts.data.SyncedContactAvatars

/**
 * The [avatars] of senders and contacts, kept in [store], with a sender's site found by [domains].
 * [contacts] finds the photo of a sender on a contact card, and knows from the cards in [cache] who
 * is on none.
 */
internal class AvatarServices(
    connections: JmapConnections,
    cache: MailCache,
    domains: PublicSuffixDomainResolver,
    store: AvatarStore,
) {
    private val images = HttpAvatarImageLoader()
    val contacts =
        SyncedContactAvatars(
            connections,
            cache,
            JmapContactAvatarSource(connections, images, websiteSwitch = true),
        )
    val avatars =
        AvatarService(contacts, images, domains = domains, cacheConfig = AvatarCacheConfig(store = store))
}

/** The avatar of each of the user's own addresses, read with [options] like any sender's. */
internal fun MailServices.ownAvatars(options: () -> AvatarOptions): JmapOwnAvatars =
    JmapOwnAvatars(connections, avatars, options)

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

    override fun kind(
        account: ConnectedAccount,
        email: String,
    ): String = own.kind(account.own, email)
}

/** The picture the sidebar shows for the account [id], for the other Otus app; null for a generated one. */
suspend fun MailServices.accountPicture(
    id: String,
    behavior: MailBehaviorState,
): ByteArray? {
    val account = accounts.account(id) ?: return null
    return account.ownAddresses
        .firstOrNull()
        ?.let { ownAvatars(behavior::avatarOptions).avatar(id, it, account.name) }
        ?.toShared()
}
