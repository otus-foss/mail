package com.otusfoss.mail.feature.contacts.data

import com.otusfoss.core.avatar.FileAvatarStore
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.storage.KeyLife
import com.otusfoss.core.storage.MarkingTextCipher
import com.otusfoss.core.storage.isSealedBytes
import com.otusfoss.mail.app.MailServices
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The photo files on a real disk: sealed, bounded, and gone with their account. */
class ContactPhotoFilesTest {
    private val folder: File = Files.createTempDirectory("contact-photos").toFile()
    private val cipher = MarkingTextCipher()

    @AfterTest
    fun deleteFolder() {
        folder.deleteRecursively()
    }

    private fun photosIn(directory: File = folder) = ContactPhotoStore(contactPhotoFiles(directory.path, cipher))

    /** The photo of [blob], and whether it had to be downloaded. */
    private suspend fun ContactPhotoStore.shown(
        blob: String,
        loginId: String = "ada",
    ): Pair<List<Byte>?, Boolean> {
        var downloaded = false
        val bytes =
            photo(contactPhotoKey(loginId, "c1", blob)) {
                downloaded = true
                blob.encodeToByteArray()
            }
        return bytes?.toList() to downloaded
    }

    private fun String.bytes() = encodeToByteArray().toList()

    @Test
    fun removingAnAccountDeletesOnlyItsPhotos() =
        runTest {
            val logins = InMemoryLoginStore()
            logins.save(JmapLogin("ada", "https://mail.example.org/jmap/session", "ada@example.org", "Ada"), "secret")
            logins.save(JmapLogin("bob", "https://mail.example.com/jmap/session", "bob@example.com", "Bob"), "secret")
            photosIn().shown("b1", "ada")
            val adas = folder.list().orEmpty().toSet()
            photosIn().shown("b1", "bob")

            MailServices(logins, contactPhotoFiles = contactPhotoFiles(folder.path, cipher)).accounts.remove("ada")

            val left = folder.list().orEmpty().toSet()
            assertEquals(1, left.size)
            assertTrue(left.none { it in adas })
            assertEquals("b1".bytes() to false, photosIn().shown("b1", "bob"))
            assertEquals("b1".bytes() to true, photosIn().shown("b1", "ada"), "Signing in again downloads it")
        }

    @Test
    fun aPhotoIsSealedAndOpensOnlyUnderItsOwnName() =
        runTest {
            photosIn().shown("b1")
            val first = folder.listFiles().orEmpty().single()
            val record = first.readBytes()
            assertTrue(isSealedBytes(record.copyOfRange(RECORD_HEADER, record.size)))
            photosIn().shown("b2")
            folder
                .listFiles()
                .orEmpty()
                .single { it != first }
                .writeBytes(record)

            assertEquals("b2".bytes() to true, photosIn().shown("b2"))
            assertEquals("b2".bytes() to false, photosIn().shown("b2"))
        }

    @Test
    fun aKeyForThisProcessOnlyReplacesNoKeptPhoto() =
        runTest {
            photosIn().shown("b1")
            val kept =
                folder
                    .listFiles()
                    .orEmpty()
                    .single()
                    .readBytes()
            val passing = MarkingTextCipher(KeyLife.ProcessOnly)
            ContactPhotoStore(contactPhotoFiles(folder.path, passing)).shown("b2")
            assertContentEquals(
                kept,
                folder
                    .listFiles()
                    .orEmpty()
                    .single()
                    .readBytes(),
            )
        }

    @Test
    fun aDiskThatTakesNoFileStillShowsThePhoto() =
        runTest {
            val blocked = File(folder, "file").apply { writeText("not a folder") }
            repeat(2) { assertEquals("b1".bytes() to true, photosIn(blocked).shown("b1")) }
        }

    @Test
    fun everyPhotoTheContactListShowsStaysOnTheDevice() =
        runTest {
            val blobs = List(500) { "b$it" }
            photosIn().let { first -> blobs.forEach { first.shown(it) } }
            val next = photosIn()
            assertEquals(0, blobs.count { next.shown(it).second })
        }

    @Test
    fun photosThatDoNotAllFitKeepTheOnesAlreadyThere() =
        runTest {
            val blobs = List(6) { "b$it" }
            var now = 0L

            suspend fun downloads(): List<String> {
                val photos = ContactPhotoStore(FileAvatarStore(folder.path, maxEntries = 4), nowMillis = { now++ })
                return blobs.filter { photos.shown(it).second }
            }

            assertEquals(blobs, downloads())
            repeat(2) { assertEquals(listOf("b4", "b5"), downloads()) }
        }

    private companion object {
        /** The creation time and the kind of record, which `FileAvatarStore` writes first. */
        const val RECORD_HEADER = 9
    }
}
