package com.otusfoss.mail.testing

import com.otusfoss.core.avatar.AvatarCacheKey
import com.otusfoss.core.avatar.AvatarStore
import com.otusfoss.core.avatar.StoredAvatar

/** Keeps avatars in [entries], which a test can look into. */
internal class InMemoryAvatarStore : AvatarStore {
    val entries = mutableMapOf<AvatarCacheKey, StoredAvatar>()

    override suspend fun read(key: AvatarCacheKey): StoredAvatar? = entries[key]

    override suspend fun write(
        key: AvatarCacheKey,
        entry: StoredAvatar,
    ) {
        entries[key] = entry
    }

    override suspend fun clear() = entries.clear()

    override suspend fun removeAccount(account: String) {
        entries.keys.removeAll { it.account == account }
    }
}
