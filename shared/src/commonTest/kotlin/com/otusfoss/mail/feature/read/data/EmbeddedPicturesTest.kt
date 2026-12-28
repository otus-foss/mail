package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.storage.KeyLife
import com.otusfoss.core.storage.MarkingTextCipher
import com.otusfoss.core.storage.TextCipher
import com.otusfoss.core.storage.isSealedBytes
import com.otusfoss.mail.core.files.DownloadFolder
import com.otusfoss.mail.core.files.DownloadFolderException
import com.otusfoss.mail.core.files.GrowingFile
import com.otusfoss.mail.core.files.InMemoryDownloadFolder
import com.otusfoss.mail.core.files.StoredEntry
import com.otusfoss.mail.core.files.StoredKey
import com.otusfoss.mail.core.files.write
import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class EmbeddedPicturesTest {
    private var now = 1_000L
    private val folder = InMemoryDownloadFolder { now }
    private val key = pictureKey("ada", "a1", "b-logo")
    private val bytes = byteArrayOf(1, 2, 3)

    private fun pictures(
        folder: DownloadFolder = this.folder,
        budgetBytes: Long = 1_000,
        cipher: TextCipher = MarkingTextCipher(),
    ) = EmbeddedPictures(folder, AttachmentRetention(folder, budgetBytes), cipher)

    private suspend fun attachment(
        id: String,
        size: Int,
    ) = folder.write(StoredKey(key.group, id), "report.pdf") { append -> append(ByteArray(size)) }

    @Test
    fun aKeptPictureIsSealedAndReadsBack() =
        runTest {
            pictures().keep(key, bytes)

            assertContentEquals(bytes, pictures().read(key))
            assertTrue(isSealedBytes(assertNotNull(folder.read(key))))
        }

    @Test
    fun aPictureBelongsToItsLoginAccountAndBlob() =
        runTest {
            pictures().keep(key, bytes)
            val others =
                listOf(
                    pictureKey("bob", "a1", "b-logo"),
                    pictureKey("ada", "a2", "b-logo"),
                    pictureKey("ada", "a1", "b-photo"),
                )
            others.forEach { assertNull(pictures().read(it)) }

            // The same file copied to another key does not open there.
            val sealed = assertNotNull(folder.read(key))
            others.forEach { other ->
                folder.write(other, "picture") { append -> append(sealed) }
                assertNull(pictures().read(other))
            }
        }

    @Test
    fun aDamagedFileReadsAsMissingUntilItIsKeptAgain() =
        runTest {
            val damages = listOf<(ByteArray) -> ByteArray>({ it.copyOf(it.size / 2) }, { ByteArray(0) }, { bytes })
            damages.forEach { damage ->
                pictures().keep(key, bytes)
                val damaged = damage(assertNotNull(folder.read(key)))
                folder.write(key, "picture") { append -> append(damaged) }
                assertNull(pictures().read(key))
            }

            pictures().keep(key, bytes)
            assertContentEquals(bytes, pictures().read(key))
        }

    @Test
    fun aDraftPictureIsDownloadedOncePerBlobAndLeavesWithItsAccount() =
        runTest {
            var downloads = 0

            suspend fun draw(blobId: String) =
                pictures()
                    .draftPicture(AttachmentBlob("ada", blobId)) { Result.success(byteArrayOf((++downloads).toByte())) }
                    .getOrThrow()

            draw("b-first")
            assertContentEquals(byteArrayOf(1), draw("b-first"))
            assertContentEquals(byteArrayOf(2), draw("b-replaced"))

            AttachmentRetention(folder).forget("ada")
            assertContentEquals(byteArrayOf(3), draw("b-first"))
        }

    @Test
    fun aDraftPictureThatFailedOrIsTooLargeToShowIsNotKept() =
        runTest {
            val blob = AttachmentBlob("ada", "b-draft")
            val large = ByteArray(MAX_INLINE_BYTES.toInt() + 1)

            assertTrue(pictures().draftPicture(blob) { Result.failure(IllegalStateException()) }.isFailure)
            assertContentEquals(large, pictures().draftPicture(blob) { Result.success(large) }.getOrThrow())
            assertTrue(folder.entries().isEmpty())
        }

    @Test
    fun aKeyThatLastsOnlyThisProcessReplacesNothing() =
        runTest {
            pictures().keep(key, bytes)
            pictures(cipher = MarkingTextCipher(KeyLife.ProcessOnly)).keep(key, byteArrayOf(9))

            assertContentEquals(bytes, pictures().read(key))
        }

    @Test
    fun aDeviceThatCannotStoreKeepsNothingAndDoesNotFail() =
        runTest {
            val full =
                object : DownloadFolder by folder {
                    override suspend fun resume(
                        key: StoredKey,
                        name: String,
                        fill: suspend (GrowingFile) -> Unit,
                    ): StoredEntry = throw DownloadFolderException("disk full")

                    override suspend fun entries(): List<StoredEntry> = throw DownloadFolderException("disk full")
                }
            pictures(full).keep(key, bytes)
            pictures(full).fitBudget()

            assertNull(pictures(full).read(key))
        }

    @Test
    fun aSaveCancelledAfterItsFileLandedTakesItBack() =
        runTest {
            val slow =
                object : DownloadFolder by folder {
                    override suspend fun resume(
                        key: StoredKey,
                        name: String,
                        fill: suspend (GrowingFile) -> Unit,
                    ): StoredEntry {
                        folder.resume(key, name, fill)
                        awaitCancellation()
                    }
                }
            val save = launch { pictures(slow).keep(key, bytes) }
            runCurrent()
            assertEquals(1, folder.entries().size)
            save.cancel()
            save.join()

            assertTrue(folder.entries().isEmpty())
        }

    @Test
    fun picturesNeverPushOutAnAttachment() =
        runTest {
            attachment("opened", 600)
            val keys = (1..3).map { pictureKey("ada", "a1", "b$it") }
            keys.forEach { picture ->
                now += 1
                folder.write(picture, "picture") { append -> append(ByteArray(300)) }
            }
            pictures().fitBudget()

            // The attachment is the oldest file, yet only the newest picture fits beside it.
            assertEquals(setOf("opened", keys.last().id), folder.entries().map { it.key.id }.toSet())
        }

    @Test
    fun anAttachmentTakesRoomFromPicturesFirst() =
        runTest {
            attachment("opened", 500)
            now += 1
            folder.write(key, "picture") { append -> append(ByteArray(300)) }
            now += 1
            val downloaded = attachment("downloaded", 400)
            AttachmentRetention(folder, budgetBytes = 1_000).fitBudget(newest = downloaded.key)

            assertEquals(setOf("opened", "downloaded"), folder.entries().map { it.key.id }.toSet())
        }
}
