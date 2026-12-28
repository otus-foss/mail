package com.otusfoss.mail.core.files

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

/**
 * Downloaded files in the folder at [root], which each platform keeps out of backups; see
 * docs/storage.md. Each file has a folder `group/id/` holding the file under its own name, so the
 * app that opens it sees that name, plus a `.kept` mark when the user keeps it, a `.partial` file
 * while it downloads, and a `.interrupted` file once its transfer broke off. The file's
 * modification time records its last use.
 */
class FileDownloadFolder(
    root: String,
    /** A write stops once less than this is free, so no file can take the last of the disk. */
    private val reserveBytes: Long = RESERVE_BYTES,
) : DownloadFolder {
    private val root = Path(root)
    private val StoredKey.folder get() = Path(root, group, id)

    override suspend fun find(key: StoredKey): StoredEntry? =
        disk("find") {
            val file = contentOf(key.folder) ?: return@disk null
            markUsed(file)
            entryOf(key, file)
        }

    override suspend fun resume(
        key: StoredKey,
        name: String,
        fill: suspend (GrowingFile) -> Unit,
    ): StoredEntry =
        disk("write") {
            prepareDownloadRoot(root)
            val folder = key.folder
            val partial = Path(folder, PARTIAL)
            val interrupted = Path(folder, INTERRUPTED)
            try {
                SystemFileSystem.createDirectories(folder)
                // What a process that was killed left may lack bytes, so it never continues.
                SystemFileSystem.delete(partial, mustExist = false)
                if (SystemFileSystem.exists(interrupted)) moveFile(interrupted, partial)
                FileOnDisk(partial) { usableBytes(folder) >= reserveBytes }.use { fill(it) }
                contentOf(folder)?.let { SystemFileSystem.delete(it) }
                val file = Path(folder, safeFileName(name))
                moveFile(partial, file)
                entryOf(key, file)
            } catch (error: TransferInterruptedException) {
                // A cancel can surface as a broken transfer too, and must leave nothing.
                if (currentCoroutineContext().isActive && sizeOf(partial) > 0) moveFile(partial, interrupted)
                throw error
            } finally {
                SystemFileSystem.delete(partial, mustExist = false)
            }
        }

    override suspend fun read(key: StoredKey): ByteArray? =
        disk("read") {
            val file = contentOf(key.folder) ?: return@disk null
            SystemFileSystem.source(file).buffered().use { it.readByteArray() }
        }

    override suspend fun setKept(
        key: StoredKey,
        kept: Boolean,
    ): Boolean =
        disk("mark") {
            val folder = key.folder
            if (contentOf(folder) == null) return@disk false
            val mark = Path(folder, KEPT)
            if (kept) SystemFileSystem.sink(mark).close() else SystemFileSystem.delete(mark, mustExist = false)
            true
        }

    override suspend fun entries(): List<StoredEntry> =
        disk("list") {
            fileFolders(root).mapNotNull { (key, folder) -> contentOf(folder)?.let { entryOf(key, it) } }
        }

    override suspend fun parts(): List<StoredPart> =
        disk("list") {
            fileFolders(root).mapNotNull { (key, folder) ->
                val part = Path(folder, INTERRUPTED)
                if (SystemFileSystem.exists(part)) StoredPart(key, sizeOf(part), modifiedAtMillis(part)) else null
            }
        }

    override suspend fun deletePart(key: StoredKey) {
        disk("delete") { SystemFileSystem.delete(Path(key.folder, INTERRUPTED), mustExist = false) }
    }

    override suspend fun delete(key: StoredKey) {
        disk("delete") { deleteAll(key.folder) }
    }

    override suspend fun deleteGroup(group: String) {
        disk("delete") { deleteAll(Path(root, group)) }
    }

    override suspend fun dropUnfinished() {
        disk("clean") {
            fileFolders(root).forEach { (_, folder) ->
                listOf(PARTIAL, INTERRUPTED).forEach { SystemFileSystem.delete(Path(folder, it), mustExist = false) }
                if (contentOf(folder) == null) deleteAll(folder)
            }
        }
    }
}

private const val PARTIAL = ".partial"
private const val INTERRUPTED = ".interrupted"
private const val KEPT = ".kept"
private const val RESERVE_BYTES = 128L * 1024 * 1024

private fun entryOf(
    key: StoredKey,
    file: Path,
) = StoredEntry(
    key,
    file.toString(),
    sizeOf(file),
    modifiedAtMillis(file),
    file.parent?.let { SystemFileSystem.exists(Path(it, KEPT)) } ?: false,
)

/** The finished file in [folder]: the one whose name does not start with a dot. */
private fun contentOf(folder: Path): Path? =
    if (!SystemFileSystem.exists(folder)) {
        null
    } else {
        SystemFileSystem
            .list(folder)
            .firstOrNull { !it.name.startsWith(".") && SystemFileSystem.metadataOrNull(it)?.isRegularFile == true }
    }

/** The folder of every file and part under [root], with its key. */
private fun fileFolders(root: Path): List<Pair<StoredKey, Path>> =
    childFolders(root).flatMap { group -> childFolders(group).map { StoredKey(group.name, it.name) to it } }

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

private fun sizeOf(file: Path): Long = SystemFileSystem.metadataOrNull(file)?.size ?: 0L

/**
 * The file at [path], filled after the bytes it has. A full or failing disk throws
 * [DownloadFolderException]. A plain [IOException] here would read as a network failure to the JMAP
 * client that calls back.
 */
private class FileOnDisk(
    private val path: Path,
    private val hasRoom: () -> Boolean,
) : GrowingFile,
    AutoCloseable {
    private var output = SystemFileSystem.sink(path, append = true).buffered()
    override var bytes = sizeOf(path)
        private set

    override suspend fun append(piece: ByteArray) =
        writing {
            if (!hasRoom()) throw DownloadFolderException("The disk is almost full")
            output.write(piece)
            bytes += piece.size
        }

    override suspend fun restart() =
        writing {
            output.close()
            output = SystemFileSystem.sink(path).buffered()
            bytes = 0
        }

    override fun close() = output.close()

    private inline fun writing(block: () -> Unit) {
        try {
            block()
        } catch (error: IOException) {
            throw DownloadFolderException("Cannot write a downloaded file", error)
        }
    }
}

/** Runs [block] on the IO dispatcher, reporting disk failures as [DownloadFolderException]. */
private suspend fun <T> disk(
    action: String,
    block: suspend () -> T,
): T =
    withContext(Dispatchers.IO) {
        reportingDiskFailures({ DownloadFolderException("Cannot $action a downloaded file", it) }, block)
    }
