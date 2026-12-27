package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.storage.KeyLife
import com.otusfoss.core.storage.TextCipher
import com.otusfoss.core.storage.storedName
import com.otusfoss.mail.core.files.markUsed
import com.otusfoss.mail.core.files.moveFile
import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.MAX_IMAGE_BYTES
import com.otusfoss.mail.core.remoteimages.domain.RemoteImageCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlin.concurrent.Volatile

/**
 * Remote images kept on disk in the app-private folder at [root], which [prepareRemoteImageRoot]
 * keeps out of backups with the platform's file protection, once per process; see docs/storage.md.
 * Each image is one file, `<sha256(login)>/<sha256(url)>`, so no address or login ever becomes a
 * path. The names are unsalted hashes, like every `storedName`, so someone who can list the app's
 * files and guesses an address can tell it is kept. Each file is sealed by [cipher] and tied to both
 * names, so a file copied over another does not open. One that does not open reads as missing and
 * is deleted, unless the cipher's key lasts only this process; a cipher that throws reads as missing
 * and deletes nothing.
 *
 * A file is the cipher's sealed bytes of one type byte and the image's bytes, with no text in
 * between, so it takes only a few dozen bytes more than its image; the budget counts that real size
 * on disk. A file sealed as Base64 text by an earlier, unreleased build does not open, so it reads
 * as missing and goes.
 *
 * The cache keeps at most [maxBytes] of sealed files across all logins: after a write that goes
 * over, it drops the least recently used until they take 90% of it; a file's modification time
 * records its last use. A login that [forget] removed reads as empty and keeps nothing for the rest
 * of this process, even if it is added again, unless [restore] says its removal stopped. A write
 * also keeps nothing for a login that [loginExists] no longer knows, checked under the same lock as
 * [forget], so a download that finishes after its account was removed cannot bring the account's
 * folder back, in this process or after a restart.
 */
class FileRemoteImageCache(
    root: String,
    private val cipher: TextCipher,
    private val loginExists: suspend (String) -> Boolean,
    private val maxBytes: Long = REMOTE_IMAGE_CACHE_BYTES,
) : RemoteImageCache {
    private val root = Path(root)
    private val lock = Mutex()

    /** Replaced, never changed, under [lock], so reads may check it without the lock. */
    @Volatile
    private var forgotten: Set<String> = emptySet()

    /** Whether this process made sure the folder exists, out of backups and protected; again once it is gone. */
    private var rootPrepared = false

    /** The bytes the files take, counted on the first write and kept up to date after; null to count again. */
    private var usedBytes: Long? = null

    override suspend fun read(
        loginId: String,
        url: String,
    ): CachedImage? =
        if (loginId in
            forgotten
        ) {
            null
        } else {
            readKept(root.imageFile(loginId, url), contextOf(loginId, url))
        }

    override suspend fun contains(
        loginId: String,
        url: String,
    ): Boolean = loginId !in forgotten && disk { SystemFileSystem.exists(root.imageFile(loginId, url)) } == true

    override suspend fun write(
        loginId: String,
        url: String,
        image: CachedImage,
    ): Boolean {
        val sealed = sealedImage(cipher, image, contextOf(loginId, url)) ?: return false
        return lock.withLock {
            val saved = withContext(Dispatchers.IO) { guarded { loginExists(loginId) } }.getOrNull() == true
            loginId !in forgotten && saved && disk { keep(root.imageFile(loginId, url), sealed) } == true
        }
    }

    override suspend fun bytes(loginId: String): Long =
        disk { childrenOf(Path(root, storedName(loginId))).sumOf(::sizeOf) } ?: 0L

    override suspend fun forget(loginId: String): Boolean =
        lock.withLock {
            forgotten = forgotten + loginId
            usedBytes = null
            disk { deleteAll(Path(root, storedName(loginId))) } == true
        }

    override suspend fun restore(loginId: String) = lock.withLock { forgotten = forgotten - loginId }

    override suspend fun forgetAllBut(savedLogins: suspend () -> Collection<String>?): Boolean =
        lock.withLock {
            val saved = withContext(Dispatchers.IO) { guarded { savedLogins() } }.getOrNull() ?: return@withLock true
            val kept = saved.map(::storedName).toSet()
            usedBytes = null
            disk { childFolders(root).filter { it.name !in kept }.map(::deleteAll).all { it } } == true
        }

    /**
     * The image in [file]. A file that is missing, or that the disk cannot read now, such as before
     * the first unlock, stays. A file larger than any sealed image could be is deleted unread.
     */
    private suspend fun readKept(
        file: Path,
        context: String,
    ): CachedImage? {
        val oversized = isOversized(file)
        if (oversized) dropWhenStill(file) { isOversized(file) }
        val sealed = (if (oversized) null else disk { bytesOf(file) }) ?: return null
        val opened = openedImage(cipher, sealed, context)
        val image = opened.getOrNull()
        if (image != null) {
            disk { markUsed(file) }
        } else if (opened.isSuccess) {
            dropWhenStill(file) { isUnopened(cipher, file, context) }
        }
        return image
    }

    /**
     * Writes [sealed] to [file] through a temporary file and a move, then trims the cache. A trim
     * that fails keeps the write; the next one counts the files again.
     */
    private fun keep(
        file: Path,
        sealed: ByteArray,
    ): Boolean {
        if (!rootPrepared || SystemFileSystem.metadataOrNull(root)?.isDirectory != true) {
            rootPrepared = false
            prepareRemoteImageRoot(root)
            rootPrepared = true
        }
        val folder = file.parent ?: return false
        val temporary = Path(folder, ".${file.name}$PARTIAL")
        try {
            SystemFileSystem.createDirectories(folder)
            SystemFileSystem.sink(temporary).buffered().use { it.write(sealed) }
            val replaced = sizeOf(file)
            moveFile(temporary, file)
            usedBytes = usedBytes?.plus(sizeOf(file) - replaced)
        } finally {
            attempt { SystemFileSystem.delete(temporary, mustExist = false) }
        }
        val full = (usedBytes ?: Long.MAX_VALUE) > maxBytes
        if (full && !attempt { usedBytes = trimmed(root, file, maxBytes) }) usedBytes = null
        return true
    }

    /** Deletes [file] under the lock when [stillBroken] still says so, so a write that replaced it meanwhile stays. */
    private suspend fun dropWhenStill(
        file: Path,
        stillBroken: suspend () -> Boolean,
    ) {
        lock.withLock {
            if (stillBroken()) {
                disk { SystemFileSystem.delete(file, mustExist = false) }
                usedBytes = null
            }
        }
    }

    private companion object {
        const val PARTIAL = ".partial"
    }
}

/** Drops the least recently used files under [root] down to 90% of [maxBytes], always keeping [newest]; what stays. */
private fun trimmed(
    root: Path,
    newest: Path,
    maxBytes: Long,
): Long {
    val images = storedImages(root).sortedBy { it.usedAt }
    val target = maxBytes - maxBytes / LOW_WATER_DIVISOR
    var total = images.sumOf { it.size }
    for (image in images) {
        if (total <= target) break
        if (image.path != newest && attempt { SystemFileSystem.delete(image.path, mustExist = false) }) {
            total -= image.size
        }
    }
    return total
}

private const val LOW_WATER_DIVISOR = 10

/** The file of [url]'s image under [loginId] in this root folder. */
private fun Path.imageFile(
    loginId: String,
    url: String,
) = Path(this, storedName(loginId), storedName(url))

/** Whether [file] holds something no cipher could open as an image: no sealing is that large. */
private suspend fun isOversized(file: Path): Boolean = (disk { sizeOf(file) } ?: 0L) > MAX_SEALED_IMAGE_BYTES

/**
 * Whether [file] definitely does not open with [cipher]; a cipher that throws, or a key that lasts
 * only this process, says nothing about it.
 */
private suspend fun isUnopened(
    cipher: TextCipher,
    file: Path,
    context: String,
): Boolean {
    val opened = disk { bytesOf(file) }?.let { openedImage(cipher, it, context) }
    return cipher.keyLife != KeyLife.ProcessOnly && opened != null && opened.isSuccess && opened.getOrNull() == null
}

/** The sealing context of an image: both names of its file, so a moved or swapped file does not open. */
private fun contextOf(
    loginId: String,
    url: String,
) = "remote-image:${storedName(loginId)}/${storedName(url)}"

/**
 * The most bytes a sealed image file may take: the largest image, its type byte, and room for any
 * cipher's header, nonce, padding, and tag or MAC, which take well under a kilobyte.
 */
internal const val MAX_SEALED_IMAGE_BYTES: Long = MAX_IMAGE_BYTES + 1 + 4096

/** The budget of the device's remote images across all logins. */
const val REMOTE_IMAGE_CACHE_BYTES: Long = 500L * 1024 * 1024
