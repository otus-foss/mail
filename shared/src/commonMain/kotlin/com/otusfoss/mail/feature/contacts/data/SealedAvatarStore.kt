package com.otusfoss.mail.feature.contacts.data

import com.otusfoss.core.avatar.AvatarCacheKey
import com.otusfoss.core.avatar.AvatarImage
import com.otusfoss.core.avatar.AvatarStore
import com.otusfoss.core.avatar.FileAvatarStore
import com.otusfoss.core.avatar.StoredAvatar
import com.otusfoss.core.storage.KeyLife
import com.otusfoss.core.storage.TextCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/**
 * The contact photos kept in [directory], sealed by [cipher] like the contact cards. They have a
 * folder and limits of their own, so they never push sender avatars out of theirs. [directory] is
 * in the app's private cache folder, which backups leave out. Use one per directory.
 */
fun contactPhotoFiles(
    directory: String,
    cipher: TextCipher,
): AvatarStore = SealedAvatarStore(FileAvatarStore(directory, MAX_PHOTO_BYTES, MAX_KEPT_PHOTOS), cipher)

/**
 * Seals each image with [cipher] before [store] keeps it, tied to its key, so a file copied over
 * another does not open. An image that does not open reads as missing.
 */
internal class SealedAvatarStore(
    private val store: AvatarStore,
    private val cipher: TextCipher,
) : AvatarStore by store {
    override suspend fun read(key: AvatarCacheKey): StoredAvatar? {
        val kept = store.read(key) ?: return null
        val sealed = kept.image?.bytes
        return if (sealed == null) {
            kept
        } else {
            ciphered { cipher.openBytes(sealed, contextOf(key)) }?.let { kept.copy(image = AvatarImage(it)) }
        }
    }

    /** Keeps no image while the key lasts only this process, since no later start could open it. */
    override suspend fun write(
        key: AvatarCacheKey,
        entry: StoredAvatar,
    ) {
        val image = entry.image
        if (image == null) {
            store.write(key, entry)
        } else if (cipher.keyLife != KeyLife.ProcessOnly) {
            ciphered { cipher.sealBytes(image.bytes, contextOf(key)) }
                ?.let { store.write(key, entry.copy(image = AvatarImage(it))) }
        }
    }

    /** What [work] returns, off the caller's thread; null when the platform's key store fails. */
    private suspend fun ciphered(work: () -> ByteArray?): ByteArray? =
        withContext(Dispatchers.Default) {
            try {
                work()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }

    private fun contextOf(key: AvatarCacheKey) = "avatar:${key.account.orEmpty()} ${key.value}"
}

/**
 * Room for the 500 photos the contact list shows at 256 KB each. With less room than they need, each
 * start would push photos out just before it reads them, and download them all again.
 */
private const val MAX_PHOTO_BYTES = 128L * 1024 * 1024

/** Twice what the contact list shows, so replaced photos do not push out the ones still in use. */
private const val MAX_KEPT_PHOTOS = 1_000
