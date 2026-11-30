package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.storage.KeyLife
import com.otusfoss.core.storage.TextCipher
import com.otusfoss.core.storage.storedName
import com.otusfoss.mail.core.files.DownloadFolderException
import com.otusfoss.mail.core.files.markUsed
import com.otusfoss.mail.core.files.modifiedAtMillis
import com.otusfoss.mail.core.files.moveFile
import com.otusfoss.mail.core.files.prepareDownloadRoot
import com.otusfoss.mail.core.files.reportingDiskFailures
import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.RemoteImageCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.writeString

/**
 * Remote images kept on disk in the folder at [root], which each platform keeps app-private and out
 * of backups like the attachments folder; see docs/storage.md. Each image is one file,
 * `<sha256(login)>/<sha256(url)>`, so no address or login ever becomes a path, sealed by [cipher]
 * and tied to both names, so a file copied over another does not open. One that does not open reads
 * as missing and is deleted, unless the cipher's key lasts only this process.
 *
 * The cache keeps at most [maxBytes] of sealed files across all logins, dropping the least recently
 * used first after each write; a file's modification time records its last use. A write keeps
 * nothing for a login that [forget] removed in this process or that [loginExists] no longer knows,
 * checked under the same lock as [forget], so a download that finishes after its account was
 * removed cannot bring the account's folder back, in this process or after a restart.
 */
class FileRemoteImageCache(
    root: String,
    private val cipher: TextCipher,
    private val loginExists: suspend (String) -> Boolean,
    private val maxBytes: Long = REMOTE_IMAGE_CACHE_BYTES,
) : RemoteImageCache {
    private val root = Path(root)
    private val lock = Mutex()
    private val forgotten = mutableSetOf<String>()

    /** The bytes the files take, counted on the first write and kept up to date after; null to count again. */
    private var usedBytes: Long? = null

    override suspend fun read(
        loginId: String,
        url: String,
    ): CachedImage? {
        val file = fileOf(loginId, url)
        val context = contextOf(loginId, url)
        // A file that is missing, or that the disk cannot read now, such as before the first unlock, stays.
        val text = disk { textOf(file) } ?: return null
        val image = openImage(cipher, text, context)
        if (image == null) dropUnopened(file, context) else disk { markUsed(file) }
        return image
    }

    override suspend fun contains(
        loginId: String,
        url: String,
    ): Boolean = disk { SystemFileSystem.exists(fileOf(loginId, url)) } == true

    override suspend fun write(
        loginId: String,
        url: String,
        image: CachedImage,
    ): Boolean =
        lock.withLock {
            if (loginId in forgotten || !loginExists(loginId)) return@withLock false
            disk { keep(fileOf(loginId, url), sealImage(cipher, image, contextOf(loginId, url))) } == true
        }

    override suspend fun forget(loginId: String) {
        lock.withLock {
            forgotten += loginId
            usedBytes = null
            disk { deleteAll(Path(root, storedName(loginId))) }
        }
    }

    /** Deletes the images of every login but [loginIds], such as those left by a removal that failed to delete them. */
    suspend fun forgetAllBut(loginIds: Collection<String>) {
        val kept = loginIds.map(::storedName).toSet()
        lock.withLock {
            usedBytes = null
            disk { childFolders(root).filter { it.name !in kept }.forEach(::deleteAll) }
        }
    }

    /** Writes [sealed] to [file] through a temporary file and a move, then trims the cache. */
    private fun keep(
        file: Path,
        sealed: String,
    ): Boolean {
        prepareDownloadRoot(root)
        val folder = file.parent ?: return false
        val temporary = Path(folder, ".${file.name}$PARTIAL")
        try {
            SystemFileSystem.createDirectories(folder)
            SystemFileSystem.sink(temporary).buffered().use { it.writeString(sealed) }
            val replaced = sizeOf(file)
            moveFile(temporary, file)
            usedBytes = usedBytes?.plus(sizeOf(file) - replaced)
        } finally {
            SystemFileSystem.delete(temporary, mustExist = false)
        }
        trim(file)
        return true
    }

    /** Drops the least recently used files until the cache fits its budget, always keeping [newest]. */
    private fun trim(newest: Path) {
        if ((usedBytes ?: Long.MAX_VALUE) <= maxBytes) return
        val files = imageFiles().sortedBy { (file, _) -> modifiedAtMillis(file) }
        var total = files.sumOf { (_, size) -> size }
        for ((file, size) in files) {
            if (total <= maxBytes) break
            if (file != newest) {
                SystemFileSystem.delete(file, mustExist = false)
                total -= size
            }
        }
        usedBytes = total
    }

    /** Every image file with its size. A temporary file seen here was left by an earlier process, so it goes. */
    private fun imageFiles(): List<Pair<Path, Long>> {
        val (temporary, kept) =
            childFolders(
                root,
            ).flatMap { SystemFileSystem.list(it) }.partition { it.name.startsWith(".") }
        temporary.forEach { SystemFileSystem.delete(it, mustExist = false) }
        return kept.filter { SystemFileSystem.metadataOrNull(it)?.isRegularFile == true }.map { it to sizeOf(it) }
    }

    /**
     * Reads as missing, and deletes [file] when it still does not open under the lock, so a write
     * that replaced it meanwhile stays. A key that lasts only this process may open it again later.
     */
    private suspend fun dropUnopened(
        file: Path,
        context: String,
    ) {
        if (cipher.keyLife == KeyLife.ProcessOnly) return
        lock.withLock {
            disk {
                if (textOf(file)?.let { openImage(cipher, it, context) } == null) {
                    SystemFileSystem.delete(file, mustExist = false)
                    usedBytes = null
                }
            }
        }
    }

    private fun fileOf(
        loginId: String,
        url: String,
    ) = Path(root, storedName(loginId), storedName(url))

    private companion object {
        const val PARTIAL = ".partial"
    }
}

/** The sealing context of an image: both names of its file, so a moved or swapped file does not open. */
private fun contextOf(
    loginId: String,
    url: String,
) = "remote-image:${storedName(loginId)}/${storedName(url)}"

private fun textOf(file: Path): String? =
    if (SystemFileSystem.exists(file)) SystemFileSystem.source(file).buffered().use { it.readString() } else null

private fun sizeOf(file: Path): Long = SystemFileSystem.metadataOrNull(file)?.size ?: 0L

private fun childFolders(folder: Path): List<Path> =
    if (!SystemFileSystem.exists(folder)) {
        emptyList()
    } else {
        SystemFileSystem.list(folder).filter { SystemFileSystem.metadataOrNull(it)?.isDirectory == true }
    }

/** Deletes [path] and everything in it; nothing to delete counts as done. */
private fun deleteAll(path: Path) {
    if (SystemFileSystem.metadataOrNull(path)?.isDirectory == true) SystemFileSystem.list(path).forEach(::deleteAll)
    SystemFileSystem.delete(path, mustExist = false)
}

/**
 * Runs [block] on the IO dispatcher. A disk failure, as each platform reports it, gives null, so a
 * read misses and a write keeps nothing.
 */
private suspend fun <T> disk(block: () -> T): T? =
    withContext(Dispatchers.IO) {
        try {
            reportingDiskFailures({ DownloadFolderException("Cannot use a remote image file", it) }) { block() }
        } catch (_: DownloadFolderException) {
            null
        }
    }

/** The budget of the device's remote images across all logins. */
const val REMOTE_IMAGE_CACHE_BYTES: Long = 500L * 1024 * 1024
