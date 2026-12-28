package com.otusfoss.mail.core.remoteimages.domain

/**
 * The device's copy of remote images, by login and image address. Entries of one login never serve
 * another. The cache is app-private and sealed with the device storage key; it keeps at most its
 * byte budget and drops the least recently used images first.
 */
interface RemoteImageCache {
    /** The image kept for [url] under [loginId], or null, also for a forgotten login; a read counts as a use. */
    suspend fun read(
        loginId: String,
        url: String,
    ): CachedImage?

    /** Whether an image for [url] is kept under [loginId], without counting as a use. */
    suspend fun contains(
        loginId: String,
        url: String,
    ): Boolean

    /**
     * Keeps [image] for [url] under [loginId]. Returns false and keeps nothing when the login was
     * removed, even if its removal raced this write.
     */
    suspend fun write(
        loginId: String,
        url: String,
        image: CachedImage,
    ): Boolean

    /** The bytes the images of [loginId] take on the device; null when the disk cannot say. */
    suspend fun bytes(loginId: String): Long?

    /**
     * Deletes every image of [loginId], and refuses later reads and writes for it. Returns false
     * when some file could not be deleted, so the caller can try again; the refusal holds either way.
     */
    suspend fun forget(loginId: String): Boolean

    /** Reads and keeps images for [loginId] again, when the removal that [forget] was part of stopped. */
    suspend fun restore(loginId: String)

    /**
     * Deletes the images of every login but those [savedLogins] names, such as those a removal left
     * because it could not delete them, at the next start. [savedLogins] is read under the same lock
     * as each write's login check, so a login saved meanwhile keeps its images; when it gives null,
     * or throws, nothing is deleted. Returns false when some file could not be deleted.
     */
    suspend fun forgetAllBut(savedLogins: suspend () -> Collection<String>?): Boolean
}
