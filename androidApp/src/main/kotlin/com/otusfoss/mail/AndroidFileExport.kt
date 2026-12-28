package com.otusfoss.mail

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import com.otusfoss.mail.core.files.FileExport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Saves JSON files through the system's save dialog, shown by the activity in front. */
class AndroidFileExport(
    private val context: Context,
) : FileExport {
    private var launcher: ActivityResultLauncher<String>? = null
    private var pending: CompletableDeferred<Uri?>? = null

    /** Registers the dialog for [activity]; call it from `onCreate`, before the activity starts. */
    fun attach(activity: ComponentActivity) {
        val registered = activity.registerForActivityResult(CreateDocument(JSON_TYPE)) { pending?.complete(it) }
        launcher = registered
        // A newer activity may have attached before this one ends.
        activity.atEnd { if (launcher === registered) launcher = null }
    }

    override suspend fun export(
        name: String,
        bytes: ByteArray,
    ): Boolean? {
        // A second tap opens a second dialog, and only the newest one's file is written.
        pending?.complete(null)
        val chosen = CompletableDeferred<Uri?>()
        pending = chosen
        if (!show(name)) return false
        return chosen.await()?.let { uri -> withContext(Dispatchers.IO) { write(uri, bytes) } }
    }

    /** False where no activity is in front, or the device has no save dialog. */
    private fun show(name: String): Boolean =
        try {
            launcher?.launch(name) != null
        } catch (expected: ActivityNotFoundException) {
            false
        }

    /** The dialog has already created the file, so one that cannot be written is deleted again. */
    private fun write(
        uri: Uri,
        bytes: ByteArray,
    ): Boolean =
        try {
            // "wt" cuts off what a longer file, which the user chose to replace, held before.
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
                ?: throw IOException("No output for the chosen file")
            true
        } catch (expected: IOException) {
            delete(uri)
            false
        } catch (expected: SecurityException) {
            false
        }

    private fun delete(uri: Uri) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
    }

    private companion object {
        const val JSON_TYPE = "application/json"
    }
}
