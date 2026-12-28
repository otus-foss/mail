package com.otusfoss.mail.core.datemodel.data

import com.otusfoss.mail.core.datemodel.domain.DATE_MODEL
import com.otusfoss.mail.core.datemodel.domain.DateModel
import com.otusfoss.mail.core.datemodel.domain.DateModelStore
import com.otusfoss.mail.core.datemodel.domain.PublishedModel
import com.otusfoss.mail.core.dates.domain.DateJudge
import com.otusfoss.mail.core.files.DownloadFolder
import com.otusfoss.mail.core.files.StoredKey
import com.otusfoss.mail.core.files.write
import com.otusfoss.mail.core.relay.data.crypto.sha256
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlin.time.Duration.Companion.seconds

/**
 * The file of the date model [model] in [folder], a folder of its own that neither backups nor
 * device transfer copy. The file goes in, and is read, only when its SHA-256 is the one this build
 * names, so what the app runs is what was tested with it, wherever the file came from and whatever
 * became of it since.
 */
class DateModelFile(
    private val folder: DownloadFolder,
    private val model: PublishedModel = DATE_MODEL,
    createHttp: () -> HttpClient = ::downloadClient,
) : DateModelStore {
    override val version = model.version
    private val http by lazy(createHttp)
    private val key = StoredKey(GROUP, model.sha256)

    override suspend fun isHere(): Boolean = folder.find(key) != null

    override suspend fun download(onPercent: suspend (Int) -> Unit) {
        val file = http.prepareGet(model.url).execute { it.wholeFile(onPercent) }
        check(file.isTheModel()) { "The server has another file than the date model" }
        delete()
        folder.write(key, FILE_NAME) { append -> append(file) }
    }

    override suspend fun read(): DateJudge? =
        folder.read(key)?.let { file ->
            require(file.isTheModel()) { "The date model's file is damaged" }
            withContext(Dispatchers.Default) { DateModel.read(file, version) }
        }

    override suspend fun delete() = folder.deleteGroup(GROUP)

    private suspend fun ByteArray.isTheModel(): Boolean =
        withContext(Dispatchers.Default) { sha256(this@isTheModel).toHexString() == model.sha256 }

    private suspend fun HttpResponse.wholeFile(onPercent: suspend (Int) -> Unit): ByteArray {
        if (status.isBusy()) throw IOException("The date model's server answered $status")
        check(status.isSuccess()) { "The date model's download answered $status" }
        val announced = contentLength() ?: model.bytes.toLong()
        check(announced == model.bytes.toLong()) { "The date model's server has a file of $announced bytes" }
        val channel = bodyAsChannel()
        val file = ByteArray(model.bytes)
        var size = 0
        var told = 0
        while (size < file.size) {
            val read = channel.readAvailable(file, size, file.size - size)
            if (read < 0) throw IOException("The date model's download ended after $size bytes")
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

/** Whether the server may well have the file, only not now. */
private fun HttpStatusCode.isBusy(): Boolean = value >= SERVER_ERROR || this == HttpStatusCode.TooManyRequests

/** A download that stalls fails, so the settings row does not stay at one number for good. */
private fun downloadClient(): HttpClient =
    HttpClient {
        install(HttpTimeout) {
            connectTimeoutMillis = CONNECT_TIME.inWholeMilliseconds
            socketTimeoutMillis = SILENT_TIME.inWholeMilliseconds
        }
    }

private const val SERVER_ERROR = 500
private val CONNECT_TIME = 15.seconds
private val SILENT_TIME = 30.seconds
