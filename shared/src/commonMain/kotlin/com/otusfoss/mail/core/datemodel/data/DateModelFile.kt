package com.otusfoss.mail.core.datemodel.data

import com.otusfoss.mail.core.datemodel.domain.DateModel
import com.otusfoss.mail.core.files.DownloadFolder
import com.otusfoss.mail.core.files.StoredKey
import com.otusfoss.mail.core.relay.data.crypto.sha256
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.seconds

/** A date model the project published: where its file is, and the size and SHA-256 the file must have. */
class PublishedModel(
    val version: Int,
    val url: String,
    val bytes: Int,
    val sha256: String,
)

/**
 * The file of the date model [model] in [folder], a folder of its own that neither backups nor
 * device transfer copy. The file goes in only when its SHA-256 is the one this build names, so
 * what the app runs is what was tested with it, wherever the file came from.
 */
class DateModelFile(
    private val folder: DownloadFolder,
    val model: PublishedModel = DATE_MODEL,
    createHttp: () -> HttpClient = ::downloadClient,
) {
    private val http by lazy(createHttp)
    private val key = StoredKey(GROUP, model.sha256)

    suspend fun isHere(): Boolean = folder.find(key) != null

    /**
     * Downloads the file and puts it in the place of an earlier model's, telling [onPercent] how much
     * has come. Any failure throws and leaves nothing behind.
     */
    suspend fun download(onPercent: suspend (Int) -> Unit) {
        val file = http.prepareGet(model.url).execute { it.wholeFile(onPercent) }
        val digest = withContext(Dispatchers.Default) { sha256(file).toHexString() }
        check(digest == model.sha256) { "The date model's SHA-256 is $digest" }
        delete()
        folder.write(key, FILE_NAME) { append -> append(file) }
    }

    /** The model, or null when its file is not here. */
    internal suspend fun read(): DateModel? =
        folder.read(key)?.let { withContext(Dispatchers.Default) { DateModel.read(it, model.version) } }

    suspend fun delete() = folder.deleteGroup(GROUP)

    private suspend fun HttpResponse.wholeFile(onPercent: suspend (Int) -> Unit): ByteArray {
        check(status.isSuccess()) { "The date model's download answered $status" }
        val channel = bodyAsChannel()
        val file = ByteArray(model.bytes)
        var size = 0
        var told = 0
        while (size < file.size) {
            val read = channel.readAvailable(file, size, file.size - size)
            check(read >= 0) { "The date model's download ended after $size bytes" }
            size += read
            val percent = (size.toLong() * PERCENT / file.size).toInt()
            if (percent > told) onPercent(percent)
            told = percent
        }
        return file
    }

    private companion object {
        const val GROUP = "models"
        const val FILE_NAME = "date-model.bin"
        const val PERCENT = 100
    }
}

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
