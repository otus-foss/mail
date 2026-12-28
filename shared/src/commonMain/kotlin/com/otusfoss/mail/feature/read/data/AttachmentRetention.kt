package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.login.LoginLifecycle
import com.otusfoss.core.jmap.login.LoginLifecycleException
import com.otusfoss.core.storage.storedName
import com.otusfoss.mail.core.cache.SparedObject
import com.otusfoss.mail.core.files.DownloadFolder
import com.otusfoss.mail.core.files.DownloadFolderException
import com.otusfoss.mail.core.files.StoredKey
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.storage.decodedOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * When downloaded attachments and embedded pictures in [folder] leave the device. Files the user
 * keeps stay until they remove them or the account. The others are cache: the least recently used go
 * once together they pass [budgetBytes], and [trim] drops the ones unused for a while. The start of
 * a file whose download broke off counts as such a file. See docs/storage.md.
 */
class AttachmentRetention(
    private val folder: DownloadFolder,
    val budgetBytes: Long = UNKEPT_BUDGET_BYTES,
) : LoginLifecycle {
    // Marking a file kept and dropping it take turns, so no file is deleted after it was marked.
    private val marks = Mutex()

    /** Marks the file under [key] as kept; false when there is none. */
    suspend fun keep(key: StoredKey): Boolean = marks.withLock { folder.setKept(key, kept = true) }

    private suspend fun drop(key: StoredKey) {
        marks.withLock { if (folder.find(key)?.kept == false) folder.delete(key) }
    }

    /**
     * Deletes partial files left by an earlier process, unkept files last used before
     * [unusedBeforeMillis], and then the least recently used unkept files over the budget. Call
     * it once at start. False when the device failed.
     */
    suspend fun trim(unusedBeforeMillis: Long): Boolean =
        try {
            folder.dropUnfinished()
            folder
                .entries()
                .filter { !it.kept && it.usedAtMillis < unusedBeforeMillis }
                .forEach { drop(it.key) }
            fitBudget(newest = null)
            true
        } catch (expected: DownloadFolderException) {
            false
        }

    /**
     * Deletes unkept files and parts until the rest fit in the budget: embedded pictures first, so
     * none pushes out an attachment, and of each the least recently used first. The [newest] one, or
     * else the one that would go last, always stays, even when it alone is larger. Throws
     * [DownloadFolderException] when the device fails.
     */
    suspend fun fitBudget(newest: StoredKey?) {
        val files =
            folder
                .entries()
                .filterNot { it.kept }
                .map { Unkept(it.key, it.bytes, it.usedAtMillis, ::drop) }
        val parts = folder.parts().map { Unkept(it.key, it.bytes, it.usedAtMillis, folder::deletePart) }
        val unkept =
            (files + parts)
                .sortedWith(
                    compareByDescending<Unkept> { it.key == newest }
                        .thenBy { it.key.isPicture }
                        .thenByDescending { it.usedAtMillis },
                )
        val totals = unkept.runningFold(0L) { total, stored -> total + stored.bytes }.drop(1)
        unkept
            .zip(totals)
            .drop(1)
            .filter { (_, total) -> total > budgetBytes }
            .forEach { (stored, _) -> stored.delete(stored.key) }
    }

    /**
     * For each of [loginIds] with files the user keeps, whether a cached body has one of them. A
     * file opens only from its mail, so that body stays as long as the file does. Throws
     * [DownloadFolderException] when the device fails.
     */
    suspend fun mailWithKeptFiles(loginIds: List<String>): Map<String, SparedObject> {
        val kept =
            folder
                .entries()
                .filter { it.kept }
                .map { it.key }
                .toSet()
        val groups = kept.map { it.group }.toSet()
        return loginIds.filter { storedName(it) in groups }.associateWith { loginId ->
            { _, json ->
                val email = json.decodedOrNull(EmailObject.serializer())
                email?.files(html = null).orEmpty().any { it.storedKey(loginId) in kept }
            }
        }
    }

    /**
     * Deletes every file of [loginId], kept or not, as when its account is removed. Throws
     * [DownloadFolderException] when the device fails.
     */
    suspend fun forget(loginId: String) {
        folder.deleteGroup(storedName(loginId))
    }

    override suspend fun removing(loginId: String) {
        try {
            forget(loginId)
        } catch (error: DownloadFolderException) {
            throw LoginLifecycleException(error)
        }
    }

    /** A file or part the budget covers, and how it goes. */
    private class Unkept(
        val key: StoredKey,
        val bytes: Long,
        val usedAtMillis: Long,
        val delete: suspend (StoredKey) -> Unit,
    )

    private companion object {
        /** How much room unkept files take before the least recently used go. */
        const val UNKEPT_BUDGET_BYTES = 256L * 1024 * 1024
    }
}
