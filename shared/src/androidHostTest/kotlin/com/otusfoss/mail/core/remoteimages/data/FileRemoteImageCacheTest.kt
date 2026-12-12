package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.storage.KeyLife
import com.otusfoss.core.storage.MarkingTextCipher
import com.otusfoss.core.storage.SEALED_PREFIX
import com.otusfoss.core.storage.TextCipher
import com.otusfoss.core.storage.isSealedBytes
import com.otusfoss.core.storage.storedName
import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.ImageType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The disk cache on the host's file system, with the marking cipher, or an AES one where secrecy is checked. */
class FileRemoteImageCacheTest {
    private val root = Files.createTempDirectory("remote-images").toFile()
    private val logins = mutableSetOf("alice", "bob")
    private val image = CachedImage(SECRET + ByteArray(64) { it.toByte() }, ImageType.Png)

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    private fun cache(
        maxBytes: Long = REMOTE_IMAGE_CACHE_BYTES,
        keyLife: KeyLife = KeyLife.Kept,
        cipher: TextCipher = MarkingTextCipher(keyLife),
    ) = FileRemoteImageCache(root.path, cipher, { it in logins }, maxBytes)

    private fun fileOf(
        loginId: String,
        url: String,
    ) = File(File(root, storedName(loginId)), storedName(url))

    @Test
    fun keepsEachImageForItsLoginOnly() =
        runTest {
            val cache = cache()
            assertTrue(cache.write("alice", URL, image))
            val read = cache.read("alice", URL) ?: error("kept")
            assertContentEquals(image.bytes, read.bytes)
            assertEquals(ImageType.Png, read.type)
            assertTrue(cache.contains("alice", URL))
            assertNull(cache.read("bob", URL))
            assertFalse(cache.contains("bob", URL))
            assertNull(cache.read("alice", "$URL?other"))
        }

    @Test
    fun sealsRawImageBytesAtRestUnderHashedNames() =
        runTest {
            cache().write("alice", URL, image)
            assertTrue(isSealedBytes(fileOf("alice", URL).readBytes()))
            val cipher = GcmTestCipher()
            val sealing = cache(cipher = cipher)
            sealing.write("bob", URL, image)
            val stored = fileOf("bob", URL).readBytes()
            assertTrue(isSealedBytes(stored))
            assertEquals(GcmTestCipher.PREFIX + 1 + image.bytes.size + GcmTestCipher.TAG_BYTES, stored.size)
            assertFalse(stored.toList().windowed(SECRET.size).any { it == SECRET.toList() })
            assertContentEquals(image.bytes, sealing.read("bob", URL)?.bytes)
            assertTrue(root.walk().none { "alice" in it.name || "example" in it.name })
        }

    @Test
    fun refusesAndDeletesTamperedOrSwappedFiles() =
        runTest {
            listOf(MarkingTextCipher(), GcmTestCipher()).forEach { cipher ->
                root.deleteRecursively()
                val cache = cache(cipher = cipher)
                cache.write("alice", URL, image)
                cache.write("alice", OTHER_URL, CachedImage(byteArrayOf(1, 2, 3), ImageType.Gif))
                cache.write("bob", URL, image)
                fileOf("alice", OTHER_URL).copyTo(fileOf("alice", URL), overwrite = true)
                assertNull(cache.read("alice", URL))
                assertFalse(fileOf("alice", URL).exists())
                assertEquals(ImageType.Gif, cache.read("alice", OTHER_URL)?.type)
                fileOf("alice", OTHER_URL).copyTo(fileOf("bob", URL), overwrite = true)
                assertNull(cache.read("bob", URL))
                assertFalse(fileOf("bob", URL).exists())
            }
            val sealing = cache(cipher = GcmTestCipher())
            sealing.write("bob", URL, image)
            val stored = fileOf("bob", URL).readBytes()
            fileOf("bob", URL).writeBytes(stored.copyOf().also { it[20] = (it[20].toInt() xor 1).toByte() })
            assertNull(sealing.read("bob", URL))
            assertFalse(fileOf("bob", URL).exists())
            fileOf("bob", URL).writeBytes(stored.copyOf(GcmTestCipher.PREFIX + 3))
            assertNull(sealing.read("bob", URL))
        }

    @Test
    fun deletesAFileTooLargeForAnyImageWithoutOpeningIt() =
        runTest {
            val cache = cache()
            cache.write("alice", URL, image)
            fileOf("alice", URL).writeBytes(ByteArray((MAX_SEALED_IMAGE_BYTES + 1).toInt()))
            assertNull(cache.read("alice", URL))
            assertFalse(fileOf("alice", URL).exists())
        }

    @Test
    fun keepsNothingWhenTheRootIsNotAFolderAndPreparesItAgainOnceItIsGone() =
        runTest {
            val cache = cache()
            root.deleteRecursively()
            root.writeText("not a folder")
            assertFalse(cache.write("alice", URL, image))
            root.delete()
            assertTrue(cache.write("alice", URL, image))
            root.deleteRecursively()
            assertTrue(cache.write("alice", OTHER_URL, image))
            assertTrue(fileOf("alice", OTHER_URL).isFile)
        }

    @Test
    fun aFileSealedAsTextByAnEarlierBuildReadsAsMissing() =
        runTest {
            val cipher = MarkingTextCipher()
            val context = "remote-image:${storedName("alice")}/${storedName(URL)}"
            File(root, storedName("alice")).mkdirs()
            fileOf("alice", URL).writeText(cipher.seal("Png\nAAAA", context))
            assertNull(cache().read("alice", URL))
            assertFalse(fileOf("alice", URL).exists())
        }

    @Test
    fun keepsAFileThatOnlyThisProcessesKeyCannotOpen() =
        runTest {
            cache().write("alice", URL, image)
            fileOf("alice", URL).writeText("${SEALED_PREFIX}sealed by a key this process lacks")
            assertNull(cache(keyLife = KeyLife.ProcessOnly).read("alice", URL))
            assertTrue(fileOf("alice", URL).exists())
        }

    @Test
    fun dropsTheLeastRecentlyUsedImagesAcrossLogins() =
        runTest {
            cache().write("alice", URL, image)
            val each = fileOf("alice", URL).length()
            val cache = cache(maxBytes = each * 5 / 2)
            cache.write("bob", URL, image)
            fileOf("alice", URL).setLastModified(1_000_000)
            fileOf("bob", URL).setLastModified(2_000_000)
            assertTrue(cache.read("alice", URL) != null)
            assertTrue(cache.write("alice", OTHER_URL, image))
            assertTrue(fileOf("alice", URL).exists())
            assertFalse(fileOf("bob", URL).exists())
            assertTrue(fileOf("alice", OTHER_URL).exists())
            assertTrue(root.walk().filter { it.isFile }.sumOf { it.length() } <= each * 5 / 2)
        }

    @Test
    fun trimsDownToNinetyPercentOfTheBudget() =
        runTest {
            cache().write("alice", URL, image)
            val each = fileOf("alice", URL).length()
            val cache = cache(maxBytes = each * 42 / 10)
            val urls = (1..3).map { "$URL?n=$it" }
            urls.forEach { cache.write("alice", it, image) }
            listOf(URL, *urls.toTypedArray()).forEachIndexed { index, url ->
                fileOf("alice", url).setLastModified(1_000_000L * (index + 1))
            }
            assertTrue(cache.write("bob", URL, image))
            assertFalse(fileOf("alice", URL).exists())
            assertFalse(fileOf("alice", urls[0]).exists())
            assertTrue(urls.drop(1).all { fileOf("alice", it).exists() })
            assertTrue(root.walk().filter { it.isFile }.sumOf { it.length() } <= each * 42 / 10 * 9 / 10)
        }

    @Test
    fun keepsTheNewestImageEvenWhenItAloneExceedsTheBudget() =
        runTest {
            val cache = cache(maxBytes = 10)
            assertTrue(cache.write("alice", URL, image))
            assertTrue(cache.write("alice", OTHER_URL, image))
            assertFalse(fileOf("alice", URL).exists())
            assertTrue(fileOf("alice", OTHER_URL).exists())
        }

    @Test
    fun forgettingALoginDeletesItsImagesAndRefusesLaterWrites() =
        runTest {
            val cache = cache()
            cache.write("alice", URL, image)
            cache.write("bob", URL, image)
            assertTrue(cache.forget("alice"))
            assertFalse(File(root, storedName("alice")).exists())
            assertNull(cache.read("alice", URL))
            assertFalse(cache.write("alice", URL, image))
            assertFalse(File(root, storedName("alice")).exists())
            assertTrue(cache.contains("bob", URL))
        }

    @Test
    fun aDownloadThatRacesTheRemovalCannotBringTheLoginBack() =
        runTest {
            val checking = CompletableDeferred<Unit>()
            val removed = CompletableDeferred<Unit>()
            val cache =
                FileRemoteImageCache(root.path, MarkingTextCipher(), { loginId ->
                    checking.complete(Unit)
                    removed.await()
                    loginId in logins
                })
            val write = async { cache.write("alice", URL, image) }
            checking.await()
            val forget = async { cache.forget("alice") }
            yield()
            removed.complete(Unit)
            assertTrue(write.await())
            forget.await()
            assertFalse(File(root, storedName("alice")).exists())
            assertFalse(cache.write("alice", OTHER_URL, image))
            assertFalse(File(root, storedName("alice")).exists())
        }

    @Test
    fun aRestartStillServesImagesAndRefusesRemovedLogins() =
        runTest {
            cache().write("alice", URL, image)
            cache().write("bob", URL, image)
            logins -= "bob"
            val restarted = cache()
            assertContentEquals(image.bytes, restarted.read("alice", URL)?.bytes)
            assertFalse(restarted.write("bob", OTHER_URL, image))
            assertFalse(fileOf("bob", OTHER_URL).exists())
            assertTrue(restarted.forgetAllBut { logins })
            assertFalse(File(root, storedName("bob")).exists())
            assertTrue(restarted.contains("alice", URL))
        }

    @Test
    fun aSweepWithoutTheSavedLoginsDeletesNothing() =
        runTest {
            cache().write("alice", URL, image)
            assertTrue(cache().forgetAllBut { null })
            assertTrue(cache().forgetAllBut { throw IllegalStateException("locked") })
            assertTrue(fileOf("alice", URL).exists())
        }

    @Test
    fun replacesAnImageAndCleansUpWhatAnEarlierProcessLeft() =
        runTest {
            cache().write("alice", URL, image)
            val folder = File(root, storedName("alice"))
            val leftover = File(folder, ".${storedName(URL)}.partial").apply { writeText("half") }
            val cache = cache()
            cache.write("alice", URL, CachedImage(byteArrayOf(9), ImageType.WebP))
            assertEquals(ImageType.WebP, cache.read("alice", URL)?.type)
            assertFalse(leftover.exists())
            assertEquals(listOf(storedName(URL)), File(root, storedName("alice")).list()?.toList())
        }

    private companion object {
        const val URL = "https://img.example.com/a.png"
        const val OTHER_URL = "https://img.example.com/b.png"
        val SECRET = "SECRET-PIXELS-0123456789".encodeToByteArray()
    }
}
