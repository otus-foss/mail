package com.otusfoss.mail.core.files

/**
 * Where a stored file lives: [group] and [id] are safe as folder names, such as hex digests. A
 * group holds one login's files, so removing the login drops them together.
 */
data class StoredKey(
    val group: String,
    val id: String,
)

/**
 * A complete file in the folder. [path] is the platform's path to its bytes, which the platform's
 * file handling can open or copy. [usedAtMillis] is when it was last written or found. [kept]
 * files stay until the user removes them; the others may be trimmed.
 */
data class StoredEntry(
    val key: StoredKey,
    val path: String,
    val bytes: Long,
    val usedAtMillis: Long,
    val kept: Boolean,
)

/**
 * The start of a file whose transfer broke off, which no app can open and [DownloadFolder.find] and
 * [DownloadFolder.entries] leave out. [usedAtMillis] is when its last bytes came.
 */
data class StoredPart(
    val key: StoredKey,
    val bytes: Long,
    val usedAtMillis: Long,
)

/** A file while [DownloadFolder.resume] fills it. It holds [bytes] so far. */
interface GrowingFile {
    val bytes: Long

    suspend fun append(piece: ByteArray)

    /** Drops the bytes so far, to fill the file from its start. */
    suspend fun restart()
}

/** Thrown while filling a file whose transfer broke off, so the bytes so far stay for a later try. */
class TransferInterruptedException : Exception("The transfer broke off")

/** Thrown when the device cannot store or read a file, such as a full disk. */
class DownloadFolderException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * The app's private folder for downloaded files, which neither backups nor device transfer copy.
 * Platform source sets implement it; see docs/storage.md. Failures throw [DownloadFolderException];
 * cancellation propagates.
 */
interface DownloadFolder {
    /** The complete file under [key], marked as used now; null when there is none. */
    suspend fun find(key: StoredKey): StoredEntry?

    /**
     * Fills a file named [name] under [key]: [fill] gives it each piece in order, after the part an
     * earlier try left. Until [fill] returns, the bytes go to a partial file that [find] does not
     * see. A [TransferInterruptedException] from [fill] keeps them for the next try, until
     * [dropUnfinished]. Any other failure and a cancel leave nothing behind. Any file that was there
     * stays until this one is whole. Replacing keeps its kept mark.
     */
    suspend fun resume(
        key: StoredKey,
        name: String,
        fill: suspend (GrowingFile) -> Unit,
    ): StoredEntry

    /** The bytes of the file under [key]; null when there is none. Only for small files. */
    suspend fun read(key: StoredKey): ByteArray?

    /** Marks the file under [key] kept or not; false when there is none. */
    suspend fun setKept(
        key: StoredKey,
        kept: Boolean,
    ): Boolean

    /** Every complete file, in no order. */
    suspend fun entries(): List<StoredEntry>

    /** The parts that wait for a later [resume], in no order. */
    suspend fun parts(): List<StoredPart>

    /** Deletes the part under [key], unless a [resume] took it up meanwhile. */
    suspend fun deletePart(key: StoredKey)

    /** Deletes the file under [key] and any part of it. */
    suspend fun delete(key: StoredKey)

    /** Deletes every file and part of [group], kept or not. */
    suspend fun deleteGroup(group: String)

    /** Deletes every part, also those left by a write that the process did not finish. */
    suspend fun dropUnfinished()
}

/** Writes a file as [DownloadFolder.resume] does, but always from its start. */
suspend fun DownloadFolder.write(
    key: StoredKey,
    name: String,
    fill: suspend (append: suspend (ByteArray) -> Unit) -> Unit,
): StoredEntry =
    resume(key, name) { file ->
        file.restart()
        fill(file::append)
    }
