package com.otusfoss.mail.feature.read.presentation.components

import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateOf
import com.otusfoss.mail.core.files.DownloadFolder
import com.otusfoss.mail.core.files.FileDownloadFolder
import com.otusfoss.mail.core.files.StoredKey
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.newsletters.domain.LeftNewsletters
import com.otusfoss.mail.feature.read.data.AttachmentCache
import com.otusfoss.mail.feature.read.domain.OfflineAttachments
import com.otusfoss.mail.feature.read.presentation.ReadFiles
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** An image attachment's picture, from the download to the decoded thumbnail. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AttachmentThumbnailTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val fixture = RelayFixture()
    private var downloads = 0
    private val photo = jpeg()
    private val file = MailAttachment("photo.jpg", "image/jpeg", photo.size.toLong(), "b1")
    private val folder by lazy { FileDownloadFolder(temporary.root.path) }

    @Test
    fun aPhotoDownloadsOnceAndIsNeverReadIntoMemory() =
        runTest {
            val lines = lines(Unreadable(folder))

            repeat(2) {
                val picture = assertNotNull(lines.thumbnail(fixture.page, file))
                assertEquals(150 to 75, picture.width to picture.height)
            }
            assertEquals(1, downloads)
        }

    @Test
    fun aFileDeletedBeforeItDecodesHasNoPictureUntilTheNextTry() =
        runTest {
            var deletes = true
            val lines = lines(folder) { if (deletes) File(it).delete() }
            assertNull(lines.thumbnail(fixture.page, file))

            deletes = false
            assertNotNull(lines.thumbnail(fixture.page, file))
            assertEquals(2, downloads)
        }

    @Test
    fun aBrokenFileHasNoPicture() =
        runTest {
            val broken = MailAttachment("broken.jpg", "image/jpeg", 3, "b2")

            assertNull(lines(folder, content = byteArrayOf(1, 2, 3)).thumbnail(fixture.page, broken))
        }

    /** The page's actions on [folder], where [fetched] gets each file's path before it decodes. */
    private fun lines(
        folder: DownloadFolder,
        content: ByteArray = photo,
        fetched: (String) -> Unit = {},
    ): ReadLineActions {
        val cache =
            AttachmentCache(
                { _, _, into ->
                    downloads++
                    into.append(content)
                    true
                },
                folder,
            )
        val watching =
            object : OfflineAttachments by cache {
                override suspend fun fetchForThumbnail(
                    message: MailMessage,
                    file: MailAttachment,
                ) = cache.fetchForThumbnail(message, file)?.also { fetched(it.path) }
            }
        val files = ReadFiles(downloads = watching, saved = null, printer = null)
        return ReadLineActions(fixture.context(files = files), mutableStateOf(LeftNewsletters()), openLink = {})
    }

    private fun jpeg(): ByteArray =
        ByteArrayOutputStream()
            .apply {
                Bitmap.createBitmap(1200, 600, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, this)
            }.toByteArray()

    private class Unreadable(
        folder: DownloadFolder,
    ) : DownloadFolder by folder {
        override suspend fun read(key: StoredKey): ByteArray = error("A thumbnail read the whole file")
    }
}
