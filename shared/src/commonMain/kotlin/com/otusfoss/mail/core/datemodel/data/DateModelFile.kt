package com.otusfoss.mail.core.datemodel.data

import com.otusfoss.core.models.downloadModelFile
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.mail.core.datemodel.domain.DATE_MODEL
import com.otusfoss.mail.core.datemodel.domain.DateModel
import com.otusfoss.mail.core.datemodel.domain.DateModelStore
import com.otusfoss.mail.core.datemodel.domain.PublishedModel
import com.otusfoss.mail.core.dates.domain.DateJudge
import com.otusfoss.mail.core.files.DownloadFolder
import com.otusfoss.mail.core.files.StoredKey
import com.otusfoss.mail.core.relay.data.crypto.sha256
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.seconds

class DateModelFile(
    private val folder: DownloadFolder,
    private val model: PublishedModel = DATE_MODEL,
    signingKey: String = RELEASE_KEY,
    createHttp: () -> HttpClient = ::downloadClient,
) : DateModelStore {
    private var active = model
    override val version get() = active.version
    private val http by lazy(createHttp)
    private val updates = signingKey.takeIf { it.isNotEmpty() }?.let { DateModelUpdates(it, folder) }
    private val lock = Mutex()
    private val work = CpuScheduler.shared.on(WorkPriority.Low)

    override suspend fun isHere(): Boolean =
        lock.withLock {
            active = updates?.installed(model.version) ?: model
            folder.find(active.key) != null
        }

    override suspend fun download(onPercent: suspend (Int) -> Unit) {
        val file = fetch(model, onPercent)
        lock.withLock {
            folder.write(model.key, FILE_NAME) { append -> append(file) }
            active = model
            prune(setOf(model.key))
        }
    }

    override suspend fun refresh() {
        val update = updates?.next(http, version) ?: return
        val next = update.model
        val file = fetch(next) {}
        withContext(work) { DateModel.read(file, next.version) }
        lock.withLock {
            if (next.version <= version) return
            folder.write(next.key, FILE_NAME) { append -> append(file) }
            updates.save(update)
            active = next
            prune(setOf(next.key, updates.key))
        }
    }

    private suspend fun prune(keep: Set<StoredKey>) {
        folder
            .entries()
            .map { it.key }
            .filter { it.group == MODEL_GROUP && it !in keep }
            .forEach { folder.delete(it) }
    }

    private suspend fun fetch(
        source: PublishedModel,
        onPercent: suspend (Int) -> Unit,
    ): ByteArray {
        val file = http.downloadModelFile(source.url, MAX_MODEL_BYTES, source.bytes, onPercent)
        check(file.matches(source)) { "The date model download failed verification" }
        return file
    }

    override suspend fun read(): DateJudge? =
        lock.withLock {
            folder.read(active.key)?.let { file ->
                require(file.matches(active)) { "The date model's file is damaged" }
                withContext(work) { DateModel.read(file, version) }
            }
        }

    override suspend fun delete() {
        lock.withLock {
            folder.deleteGroup(MODEL_GROUP)
            active = model
        }
    }

    private suspend fun ByteArray.matches(source: PublishedModel): Boolean =
        withContext(work) { size == source.bytes && sha256(this@matches).toHexString() == source.sha256 }
}

internal const val MODEL_GROUP = "models"
internal const val MAX_MODEL_BYTES = 32 * 1024 * 1024
internal val PublishedModel.key get() = StoredKey(MODEL_GROUP, sha256)
private const val FILE_NAME = "date-model.bin"

// An empty pin disables catalog requests until a release key is provisioned.
private const val RELEASE_KEY = ""

/** A download that stalls fails, so the settings row does not stay at one number for good. */
private fun downloadClient(): HttpClient =
    HttpClient {
        install(HttpTimeout) {
            connectTimeoutMillis = CONNECT_TIME.inWholeMilliseconds
            socketTimeoutMillis = SILENT_TIME.inWholeMilliseconds
        }
    }

private val CONNECT_TIME = 15.seconds
private val SILENT_TIME = 30.seconds
