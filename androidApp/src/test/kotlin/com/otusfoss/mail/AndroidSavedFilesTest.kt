package com.otusfoss.mail

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.mail.core.files.SaveOutcome
import com.otusfoss.mail.core.files.StoredFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/** Saving and opening an attachment use the type of its name, never an app package's type. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class AndroidSavedFilesTest {
    private val app = ApplicationProvider.getApplicationContext<OtusMailApplication>()

    private fun downloaded(
        name: String,
        type: String,
    ): StoredFile {
        val file = File(app.filesDir, "attachments/ada/$name/$name").apply { parentFile?.mkdirs() }
        file.writeBytes(byteArrayOf(1))
        return StoredFile(file.path, name, type, 1, kept = false)
    }

    private fun open(file: StoredFile): Boolean = runBlocking { AndroidSavedFiles(app).open(file) }

    private fun opened(
        name: String,
        type: String,
    ): Intent {
        assertTrue(open(downloaded(name, type)))
        return shadowOf(app).nextStartedActivity
    }

    // One test opens every file: FileProvider caches its root folder for the process, and
    // Robolectric gives each test a new files folder, so a second test's file would fall outside it.
    @Test
    fun noAttachmentOpensTheInstaller() {
        val labelled = opened("invoice.pdf", "application/vnd.android.package-archive")
        assertEquals(Intent.ACTION_VIEW, labelled.action)
        assertTrue(labelled.type != "application/vnd.android.package-archive")
        assertEquals("application/octet-stream", opened("setup.apk", "application/vnd.android.package-archive").type)

        assertFalse("A file outside the shared folder", open(StoredFile("/proc/version", "v", "text/plain", 1, false)))
        shadowOf(app).checkActivities(true)
        assertFalse("No app for the type", open(downloaded("notes.xyz", "")))
    }

    @Test
    fun mailNeverOffersToOpenItsOwnFiles() {
        listOf("application/pdf", "image/jpeg", "text/plain", "message/rfc822", "application/octet-stream").forEach {
            val view = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://${app.packageName}.files/a"), it)
            val handlers = app.packageManager.queryIntentActivities(view, PackageManager.MATCH_DEFAULT_ONLY)

            assertTrue(it, handlers.none { handler -> handler.activityInfo.packageName == app.packageName })
        }
    }

    @Test
    fun aSavedAttachmentSaysItWentToDownloads() {
        val media = Robolectric.setupContentProvider(AcceptedInserts::class.java, MediaStore.AUTHORITY)
        val copy = ByteArrayOutputStream()
        shadowOf(app.contentResolver).registerOutputStream(media.row, copy)

        val outcome = runBlocking { AndroidSavedFiles(app).save(downloaded("invoice.pdf", "application/pdf")) }

        assertEquals(SaveOutcome.Downloads, outcome)
        assertEquals(1, copy.size())
        val gone = StoredFile("/nowhere", "a.pdf", "application/pdf", 1, false)
        assertEquals(SaveOutcome.Failed, runBlocking { AndroidSavedFiles(app).save(gone) })
    }

    @Test
    fun anAttachmentDownloadsRefusesSaysSo() {
        Robolectric.setupContentProvider(RecordedInserts::class.java, MediaStore.AUTHORITY)

        val refused = runBlocking { AndroidSavedFiles(app).save(downloaded("invoice.pdf", "application/pdf")) }

        assertEquals(SaveOutcome.Failed, refused)
    }

    @Test
    fun executableTypesOpenAsPlainBytes() {
        assertEquals("application/octet-stream", viewType("tool", "Application/X-MSDownload; name=tool"))
        assertEquals("application/pdf", viewType("invoice", "application/pdf"))
    }

    private fun savedType(
        name: String,
        type: String,
    ): String? {
        val media = Robolectric.setupContentProvider(RecordedInserts::class.java, MediaStore.AUTHORITY)
        runBlocking { AndroidSavedFiles(app).save(name, type, byteArrayOf(1)) }
        // The provider refuses every name, so the timed retry arrives too and must carry the same type.
        return media.inserted
            .map { it.getAsString(MediaStore.MediaColumns.MIME_TYPE) }
            .distinct()
            .single()
    }

    @Test
    fun aSavedFileKeepsTheTypeOfItsName() {
        assertEquals("application/pdf", savedType("invoice.pdf", "application/vnd.android.package-archive"))
        assertEquals("image/jpeg", savedType("photo.jpg", "image/jpeg"))
    }

    @Test
    fun aSavedProgramWithoutAKnownExtensionIsPlainBytes() {
        assertEquals("application/octet-stream", savedType("setup", "application/vnd.android.package-archive"))
    }
}

/** Takes every insert, into one row. */
class AcceptedInserts : RecordedInserts() {
    val row: Uri = Uri.parse("content://${MediaStore.AUTHORITY}/downloads/1")

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri = row
}

/** Keeps what the app asks Downloads to insert and refuses the rest. */
open class RecordedInserts : ContentProvider() {
    val inserted = mutableListOf<ContentValues>()

    override fun onCreate() = true

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? {
        values?.let(inserted::add)
        return null
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ) = 0

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ) = 0
}
