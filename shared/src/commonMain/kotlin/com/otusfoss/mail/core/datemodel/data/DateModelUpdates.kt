package com.otusfoss.mail.core.datemodel.data

import com.otusfoss.core.models.ModelCatalog
import com.otusfoss.core.models.ModelRelease
import com.otusfoss.core.models.downloadModelFile
import com.otusfoss.mail.core.datemodel.domain.PublishedModel
import com.otusfoss.mail.core.files.DownloadFolder
import com.otusfoss.mail.core.files.StoredKey
import io.ktor.client.HttpClient
import kotlin.io.encoding.Base64
import kotlin.time.Clock

internal class DateUpdate(
    val model: PublishedModel,
    val receipt: ByteArray,
)

internal class DateModelUpdates(
    signingKey: String,
    private val folder: DownloadFolder,
) {
    val key = StoredKey(MODEL_GROUP, "catalog")
    private val catalog = ModelCatalog(signingKey.hexToByteArray(), "date-model", 1, 1, MAX_MODEL_BYTES)

    suspend fun next(
        http: HttpClient,
        version: Int,
    ): DateUpdate? {
        val bytes = http.downloadModelFile("$ROOT/catalog.json", MAX_CATALOG)
        val signature = http.downloadModelFile("$ROOT/catalog.sig", MAX_SIGNATURE)
        val release = catalog.update(bytes, signature, version, Clock.System.now().epochSeconds) ?: return null
        val header = "${release.version}\n${Base64.encode(signature)}\n"
        return DateUpdate(release.published(), header.encodeToByteArray() + bytes)
    }

    // Commit the signed catalog last. An interrupted download leaves the old file addressable.
    suspend fun save(update: DateUpdate) {
        folder.write(key, "catalog.txt") { append -> append(update.receipt) }
    }

    suspend fun installed(baseline: Int): PublishedModel? =
        folder
            .read(key)
            ?.decodeToString()
            ?.split('\n', limit = FIELD_COUNT)
            ?.takeIf { it.size == FIELD_COUNT }
            ?.let { (version, encoded, payload) ->
                val number = version.toIntOrNull()?.takeIf { it > baseline } ?: return@let null
                val signature = decodeSignature(encoded) ?: return@let null
                catalog.installed(payload.encodeToByteArray(), signature, number)?.published()
            }

    private fun decodeSignature(encoded: String): ByteArray? =
        try {
            Base64.decode(encoded)
        } catch (_: IllegalArgumentException) {
            null
        }

    private fun ModelRelease.published() = PublishedModel(version, url, bytes, sha256)

    private companion object {
        const val ROOT = "https://github.com/otus-foss/ml/releases/latest/download"
        const val MAX_CATALOG = 65_536
        const val MAX_SIGNATURE = 72
        const val FIELD_COUNT = 3
    }
}
