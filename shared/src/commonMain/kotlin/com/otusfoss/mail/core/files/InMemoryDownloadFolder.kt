package com.otusfoss.mail.core.files

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A [DownloadFolder] in memory, for tests, previews, and platforms without one. [now] gives the
 * time in milliseconds that marks a file as used.
 */
class InMemoryDownloadFolder(
    private val now: () -> Long = { 0L },
) : DownloadFolder {
    private val lock = Mutex()
    private val files = mutableMapOf<StoredKey, Held>()
    private val parts = mutableMapOf<StoredKey, Held>()

    override suspend fun find(key: StoredKey): StoredEntry? =
        lock.withLock {
            val file = files[key] ?: return@withLock null
            val used = Held(file.name, file.bytes, now(), file.kept)
            files[key] = used
            used.entry(key)
        }

    override suspend fun resume(
        key: StoredKey,
        name: String,
        fill: suspend (GrowingFile) -> Unit,
    ): StoredEntry {
        val growing = FileInMemory(lock.withLock { parts.remove(key) }?.bytes)
        try {
            fill(growing)
        } catch (error: TransferInterruptedException) {
            val part = Held(name, growing.joined(), now(), kept = false)
            if (currentCoroutineContext().isActive && growing.bytes > 0) lock.withLock { parts[key] = part }
            throw error
        }
        return lock.withLock {
            val written = Held(name, growing.joined(), now(), files[key]?.kept ?: false)
            files[key] = written
            written.entry(key)
        }
    }

    override suspend fun read(key: StoredKey): ByteArray? = lock.withLock { files[key]?.bytes }

    override suspend fun setKept(
        key: StoredKey,
        kept: Boolean,
    ): Boolean =
        lock.withLock {
            val file = files[key] ?: return@withLock false
            files[key] = Held(file.name, file.bytes, file.usedAt, kept)
            true
        }

    override suspend fun entries(): List<StoredEntry> = lock.withLock { files.map { (key, file) -> file.entry(key) } }

    override suspend fun parts(): List<StoredPart> =
        lock.withLock { parts.map { (key, part) -> StoredPart(key, part.bytes.size.toLong(), part.usedAt) } }

    override suspend fun deletePart(key: StoredKey) {
        lock.withLock { parts.remove(key) }
    }

    override suspend fun delete(key: StoredKey) {
        lock.withLock { listOf(files, parts).forEach { it.remove(key) } }
    }

    override suspend fun deleteGroup(group: String) {
        lock.withLock { listOf(files, parts).forEach { held -> held.keys.removeAll { it.group == group } } }
    }

    override suspend fun dropUnfinished() = lock.withLock { parts.clear() }
}

private class Held(
    val name: String,
    val bytes: ByteArray,
    val usedAt: Long,
    val kept: Boolean,
) {
    fun entry(key: StoredKey) =
        StoredEntry(key, "memory:${key.group}/${key.id}/$name", bytes.size.toLong(), usedAt, kept)
}

private class FileInMemory(
    start: ByteArray?,
) : GrowingFile {
    private val pieces = listOfNotNull(start).toMutableList()
    override val bytes get() = pieces.sumOf { it.size.toLong() }

    override suspend fun append(piece: ByteArray) {
        pieces += piece
    }

    override suspend fun restart() = pieces.clear()

    fun joined() = pieces.fold(ByteArray(0), ByteArray::plus)
}
