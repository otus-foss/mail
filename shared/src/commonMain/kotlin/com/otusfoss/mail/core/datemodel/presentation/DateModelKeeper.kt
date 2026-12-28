package com.otusfoss.mail.core.datemodel.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.datemodel.domain.DateModelStore
import com.otusfoss.mail.core.dates.domain.DateJudge
import com.otusfoss.mail.core.files.DownloadFolderException
import com.otusfoss.mail.core.messages.domain.BodyPrefetch
import com.otusfoss.mail.core.messages.domain.NetworkCost
import com.otusfoss.mail.core.messages.domain.allows
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

/** Where the optional date model stands on this device. */
sealed interface DateModelStatus {
    /** The user does not want it, or the device has not looked yet. */
    data object Off : DateModelStatus

    data class Downloading(
        val percent: Int,
    ) : DateModelStatus

    /** The user wants it, and its download did not finish. */
    data object Unfinished : DateModelStatus

    data object Ready : DateModelStatus
}

/**
 * Has the date model's [file] on the device while the user wants it, and only then. One per
 * process: a download goes on when the screen that started it is gone. [status] changes on
 * [scope]'s thread, the main one.
 */
class DateModelKeeper(
    private val file: DateModelStore,
    private val network: NetworkCost,
    private val scope: CoroutineScope,
) {
    var status: DateModelStatus by mutableStateOf(DateModelStatus.Off)
        private set

    private var installed by mutableStateOf(file.version)
    private var checked: TimeSource.Monotonic.ValueTimeMark? = null

    /** The version ready to judge, or null while no model is ready. */
    val version: Int? get() = installed.takeIf { status == DateModelStatus.Ready }

    private var wanted = false
    private var work: Job? = null
    private val lock = Mutex()
    private var judge: DateJudge? = null
    private var letGo: Job? = null

    /** Whether the server had no file or a wrong one, or the disk no room. Each try could load megabytes in vain. */
    private var refused = false

    /**
     * Brings the model or removes it. A download the user just [asked] for starts on any network. One
     * that was left unfinished goes on by itself only where that costs nothing, and one that was
     * [refused] not at all: a turned screen follows again too.
     */
    fun follow(
        wanted: Boolean,
        asked: Boolean,
    ) {
        val underWay = status == DateModelStatus.Ready || status is DateModelStatus.Downloading
        val settled = underWay || (refused && !asked)
        if (wanted && this.wanted && settled) return
        this.wanted = wanted
        val before = work
        work =
            scope.launch {
                before?.cancelAndJoin()
                if (wanted) bring(asked) else remove()
            }
    }

    /** Goes on with a download that the network cut, once the user is back in the app. */
    fun retry() {
        if (wanted && status == DateModelStatus.Ready && work?.isActive != true) {
            work = scope.launch { refresh() }
        }
        if (wanted && status == DateModelStatus.Unfinished && !refused) follow(wanted = true, asked = false)
    }

    /** The model, read from its file when it is first needed; null while it is not ready. */
    internal suspend fun judge(): DateJudge? =
        lock.withLock {
            if (version == null) return null
            val ready = judge ?: read().also { judge = it }
            letGo?.cancel()
            letGo = scope.launch { forgetLater() }
            ready
        }

    private suspend fun bring(asked: Boolean) {
        val may = asked || BodyPrefetch.Unmetered.allows(network)
        if (isHere(may)) {
            installed = file.version
            status = DateModelStatus.Ready
            refresh()
        } else {
            status = DateModelStatus.Unfinished
        }
    }

    private suspend fun refresh() {
        if (checked?.elapsedNow()?.let { it < CHECK_INTERVAL } == true) return
        if (!BodyPrefetch.Unmetered.allows(network)) return
        checked = TimeSource.Monotonic.markNow()
        try {
            file.refresh()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A failed check leaves the last verified version available.
        }
        lock.withLock {
            if (installed != file.version) {
                judge = null
                installed = file.version
            }
        }
    }

    /** Whether the file is on the device, once it was downloaded if it was missing and [may] be. */
    private suspend fun isHere(may: Boolean): Boolean =
        try {
            when {
                file.isHere() -> {
                    true
                }

                !may -> {
                    false
                }

                else -> {
                    refused = false
                    status = DateModelStatus.Downloading(0)
                    file.download { status = DateModelStatus.Downloading(it) }
                    true
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IllegalStateException) {
            refused = true
            false
        } catch (_: DownloadFolderException) {
            refused = true
            false
        } catch (_: Exception) {
            false
        }

    private suspend fun remove() {
        status = DateModelStatus.Off
        lock.withLock { judge = null }
        deleteFile()
    }

    private suspend fun deleteFile() {
        try {
            file.delete()
        } catch (expected: DownloadFolderException) {
            // The next start finds the switch off and deletes it then.
        }
    }

    /** A damaged file goes, so that the next start downloads it again. */
    private suspend fun read(): DateJudge? {
        val read =
            try {
                file.read()
            } catch (expected: IllegalArgumentException) {
                deleteFile()
                null
            } catch (expected: DownloadFolderException) {
                null
            }
        if (read == null) scope.launch { if (status == DateModelStatus.Ready) status = DateModelStatus.Unfinished }
        return read
    }

    /** It takes as much memory as its file, so it stays only while mail is being read. */
    private suspend fun forgetLater() {
        delay(KEPT_IN_MEMORY)
        lock.withLock { judge = null }
    }

    private companion object {
        val CHECK_INTERVAL = 1.days
        val KEPT_IN_MEMORY = 1.minutes
    }
}
