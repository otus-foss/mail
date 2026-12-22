package com.otusfoss.mail.app

import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.accounts.domain.ownAddresses
import com.otusfoss.core.accounts.presentation.AccountAvatars
import com.otusfoss.core.avatar.toShared
import com.otusfoss.core.avatar.ui.presentation.OwnAccount
import com.otusfoss.core.avatar.ui.presentation.OwnAvatarsState
import com.otusfoss.core.avatar.ui.presentation.toChipAvatarOr
import com.otusfoss.core.designsystem.shared.people.components.ChipAvatar
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState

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

/** The picture the sidebar shows for the account [id], for the other Otus app; null for a generated one. */
suspend fun MailServices.accountPicture(
    id: String,
    behavior: MailBehaviorState,
): ByteArray? {
    val account = accounts.accounts().firstOrNull { it.id == id } ?: return null
    return account.ownAddresses
        .firstOrNull()
        ?.let { ownAvatars(behavior::avatarOptions).avatar(id, it, account.name) }
        ?.toShared()
}
