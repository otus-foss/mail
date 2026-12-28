package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.files.FileDownloadFolder
import com.otusfoss.mail.core.remoteimages.data.GcmTestCipher
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** Embedded pictures in real files, sealed as on Android. */
class PictureFilesTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val key = pictureKey("ada", "a1", "b-logo")
    private val bytes = ByteArray(1_000) { it.toByte() }

    private val pictures by lazy {
        val folder = FileDownloadFolder(temporary.root.absolutePath)
        EmbeddedPictures(folder, AttachmentRetention(folder), GcmTestCipher())
    }
    private val home get() = File(temporary.root, "${key.group}/${key.id}")
    private val file get() = File(home, "picture")

    @Test
    fun nothingOfThePictureIsReadableInItsFile() =
        runBlocking {
            pictures.keep(key, bytes)

            assertContentEquals(bytes, pictures.read(key))
            assertFalse(
                file
                    .readBytes()
                    .toList()
                    .windowed(16)
                    .any { it == bytes.toList().take(16) },
            )
        }

    @Test
    fun aCutOrChangedFileIsNeverShown() =
        runBlocking {
            pictures.keep(key, bytes)
            val whole = file.readBytes()

            listOf(ByteArray(0), whole.copyOf(whole.size / 2), whole.copyOf().also { it[500] = (it[500] + 1).toByte() })
                .forEach { damaged ->
                    file.writeBytes(damaged)
                    assertNull(pictures.read(key))
                }
        }

    @Test
    fun aWriteTheProcessDidNotFinishIsNeverShown() =
        runBlocking {
            home.mkdirs()
            File(home, ".partial").writeBytes(bytes)

            assertNull(pictures.read(key))
        }
}
