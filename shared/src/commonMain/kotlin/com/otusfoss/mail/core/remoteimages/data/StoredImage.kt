package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.mail.core.files.DownloadFolderException
import com.otusfoss.mail.core.files.modifiedAtMillis
import com.otusfoss.mail.core.files.reportingDiskFailures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

/** One kept image file, with its size and last use read once, so sorting never touches the disk. */
internal class StoredImage(
    val path: Path,
    val size: Long,
    val usedAt: Long,
)

/**
 * The image files in each login folder of [root]. A temporary file seen here was left by an earlier
 * process, since writes hold the cache's lock while they list, so it goes.
 */
internal fun storedImages(root: Path): List<StoredImage> {
    val (temporary, kept) = childFolders(root).flatMap(::childrenOf).partition { it.name.startsWith(".") }
    temporary.forEach { attempt { SystemFileSystem.delete(it, mustExist = false) } }
    return kept
        .filter { SystemFileSystem.metadataOrNull(it)?.isRegularFile == true }
        .map { StoredImage(it, sizeOf(it), modifiedAtMillis(it)) }
}

internal fun bytesOf(file: Path): ByteArray? =
    if (SystemFileSystem.exists(file)) SystemFileSystem.source(file).buffered().use { it.readByteArray() } else null

internal fun sizeOf(file: Path): Long = SystemFileSystem.metadataOrNull(file)?.size ?: 0L

internal fun childFolders(folder: Path): List<Path> =
    childrenOf(folder).filter {
        SystemFileSystem.metadataOrNull(it)?.isDirectory ==
            true
    }

/**
 * Deletes [path] and everything in it, each entry on its own, so one that cannot go does not keep
 * the others. Returns whether all went; nothing to delete counts as done.
 */
internal fun deleteAll(path: Path): Boolean {
    val childrenGone = childrenOf(path).map(::deleteAll).all { it }
    return childrenGone && attempt { SystemFileSystem.delete(path, mustExist = false) }
}

/** Whether [action] ran without failing. */
internal fun attempt(action: () -> Unit): Boolean =
    try {
        action()
        true
    } catch (_: Exception) {
        false
    }

/**
 * Runs [block] on the IO dispatcher. A disk failure, as each platform reports it, gives null, so a
 * read misses and a write keeps nothing.
 */
internal suspend fun <T> disk(block: () -> T): T? =
    withContext(Dispatchers.IO) {
        try {
            reportingDiskFailures({ DownloadFolderException("Cannot use a remote image file", it) }) { block() }
        } catch (_: DownloadFolderException) {
            null
        }
    }

/** The entries of [folder], or none when it is not a folder or cannot be listed. */
internal fun childrenOf(folder: Path): List<Path> =
    try {
        entriesOf(folder)
    } catch (_: Exception) {
        emptyList()
    }

/** The entries of [folder], none when it is not a folder; a folder that cannot be listed throws. */
internal fun entriesOf(folder: Path): List<Path> =
    if (SystemFileSystem.metadataOrNull(folder)?.isDirectory == true) {
        SystemFileSystem.list(folder).toList()
    } else {
        emptyList()
    }
