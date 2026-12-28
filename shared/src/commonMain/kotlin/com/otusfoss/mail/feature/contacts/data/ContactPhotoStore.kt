package com.otusfoss.mail.feature.contacts.data

import com.otusfoss.core.avatar.AvatarCacheKey
import com.otusfoss.core.avatar.AvatarImage
import com.otusfoss.core.avatar.AvatarStore
import com.otusfoss.core.avatar.FileAvatarStore
import com.otusfoss.core.avatar.StoredAvatar
import com.otusfoss.core.jmap.login.LoginLifecycle
import com.otusfoss.core.storage.TextCipher
import com.otusfoss.mail.feature.contacts.domain.photo
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Clock

/**
 * The contact photos kept in [directory], sealed by [cipher] like the contact cards. They have a
 * folder and limits of their own, so they never push sender avatars out of theirs. [directory] is
 * in the app's private cache folder, which backups leave out. Use one per directory.
 */
fun contactPhotoFiles(
    directory: String,
    cipher: TextCipher,
): AvatarStore = FileAvatarStore(directory, cipher, MAX_PHOTO_BYTES, MAX_KEPT_PHOTOS)

/**
 * The photos servers keep as blobs, kept in [files] by login, account, and blob id. A blob id
 * always names the same bytes (RFC 8620, section 6), so a kept photo never goes stale. Removing a
 * login deletes its photos, and a download that ends after that is not kept.
 */
internal class ContactPhotoStore(
    private val files: AvatarStore,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : LoginLifecycle {
    private val lock = Mutex()

    /** How often each login was removed in this process. */
    private val removals = mutableMapOf<String, Int>()

    /** Photos no card shows any more, so a download that was still running does not keep one. */
    private var unused = emptySet<AvatarCacheKey>()

    /** The photo under [key], from the device or else from [download], whose answer is kept. */
    suspend fun photo(
        key: AvatarCacheKey,
        download: suspend () -> ByteArray?,
    ): ByteArray? {
        val removed = lock.withLock { removals[key.account] }
        return files.read(key)?.image?.bytes ?: download()?.also { keep(key, it, removed) }
    }

    /** Keeps [bytes] unless the login was removed since it had been [removed] that often. */
    private suspend fun keep(
        key: AvatarCacheKey,
        bytes: ByteArray,
        removed: Int?,
    ) = lock.withLock {
        val wanted = removals[key.account] == removed && key !in unused
        if (wanted) files.write(key, StoredAvatar(AvatarImage(bytes), created = keepingEarlier()))
    }

    /** Drops the photos that [before] shows and [now] no longer does, as after a card or its photo went. */
    suspend fun dropUnused(
        loginId: String,
        before: List<AccountContacts>,
        now: List<AccountContacts>,
    ) {
        val shown = now.photoKeys(loginId)
        val dropped = before.photoKeys(loginId) - shown
        lock.withLock {
            unused = unused - shown + dropped
            dropped
                .filter { files.read(it)?.image != null }
                // An empty record replaces the photo, and is the first to go once the folder is full.
                .forEach { files.write(it, StoredAvatar(image = null, created = 0)) }
        }
    }

    override suspend fun removing(loginId: String) = forget(loginId)

    /** Again, for a photo kept while the removal ran. */
    override suspend fun removed(loginId: String) = forget(loginId)

    private suspend fun forget(loginId: String) =
        withContext(NonCancellable) {
            lock.withLock {
                removals[loginId] = (removals[loginId] ?: 0) + 1
                files.removeAccount(loginId)
            }
        }

    /**
     * A full folder drops the records created longest ago. Counting down makes that the photo just
     * written, so the ones already kept stay. Otherwise photos that do not all fit would push each
     * other out, and every start would download them all.
     */
    private fun keepingEarlier() = Long.MAX_VALUE - nowMillis()
}

/** JMAP ids hold no space (RFC 8620, section 1.2), so one parts the account from the blob. */
internal fun contactPhotoKey(
    loginId: String,
    accountId: String,
    blobId: String,
) = AvatarCacheKey(loginId, "$accountId $blobId")

private fun List<AccountContacts>.photoKeys(loginId: String): Set<AvatarCacheKey> =
    flatMap { contacts ->
        contacts.cards
            .mapNotNull { it.photo?.blobId }
            .map { contactPhotoKey(loginId, contacts.account.id, it) }
    }.toSet()

/** Room for the 500 photos the contact list shows at 256 KB each. */
private const val MAX_PHOTO_BYTES = 128L * 1024 * 1024

/** Twice what the contact list shows, so replaced photos do not push out the ones still in use. */
private const val MAX_KEPT_PHOTOS = 1_000
