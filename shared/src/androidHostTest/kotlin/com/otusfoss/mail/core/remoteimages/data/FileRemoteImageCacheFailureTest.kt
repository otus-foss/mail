package com.otusfoss.mail.core.remoteimages.data

import com.otusfoss.core.storage.KeyLife
import com.otusfoss.core.storage.MarkingTextCipher
import com.otusfoss.core.storage.TextCipher
import com.otusfoss.core.storage.storedName
import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.ImageType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The disk cache when deletion, the cipher, or concurrent use goes wrong. */
class FileRemoteImageCacheFailureTest {
    private val root = Files.createTempDirectory("remote-images").toFile()
    private val image = CachedImage(ByteArray(256) { it.toByte() }, ImageType.Png)

    @AfterTest
    fun cleanUp() {
        root.walk().forEach { it.setWritable(true) }
        root.deleteRecursively()
    }

    private fun cache(
        cipher: TextCipher = MarkingTextCipher(),
        maxBytes: Long = REMOTE_IMAGE_CACHE_BYTES,
    ) = FileRemoteImageCache(root.path, cipher, { true }, maxBytes)

    @Test
    fun aForgottenLoginReadsAsEmptyEvenWhileItsFilesCannotGo() =
        runTest {
            val cache = cache()
            cache.write("alice", URL, image)
            val folder = File(root, storedName("alice"))
            folder.setWritable(false)
            val removed = cache.forget("alice")
            assertEquals(!folder.exists(), removed)
            assertNull(cache.read("alice", URL))
            assertFalse(cache.contains("alice", URL))
            assertFalse(cache.write("alice", URL, image))
            folder.setWritable(true)
            assertTrue(cache.forget("alice"))
            assertFalse(folder.exists())
        }

    @Test
    fun aCipherThatThrowsKeepsNothingAndDeletesNothing() =
        runTest {
            val cipher = FlakyCipher()
            val cache = cache(cipher)
            cipher.failing = true
            assertFalse(cache.write("alice", URL, image))
            cipher.failing = false
            assertTrue(cache.write("alice", URL, image))
            cipher.failing = true
            assertNull(cache.read("alice", URL))
            assertTrue(File(File(root, storedName("alice")), storedName(URL)).exists())
            cipher.failing = false
            assertContentEquals(image.bytes, cache.read("alice", URL)?.bytes)
        }

    @Test
    fun readsWhileWritesTrimStaySafe() =
        runTest {
            val cache = cache(maxBytes = 20_000)
            val urls = (1..60).map { "$URL?n=$it" }
            withContext(Dispatchers.Default) {
                val writes = urls.map { url -> async { cache.write("alice", url, image) } }
                val reads = List(300) { index -> async { cache.read("alice", urls[index % urls.size]) } }
                assertTrue(writes.awaitAll().all { it })
                reads.awaitAll().filterNotNull().forEach { assertContentEquals(image.bytes, it.bytes) }
            }
            assertTrue(root.walk().filter { it.isFile }.sumOf { it.length() } <= 20_000)
        }

    /** Seals like the marking cipher, but throws while [failing], as a Keystore that stops answering. */
    private class FlakyCipher : TextCipher {
        private val marking = MarkingTextCipher()
        var failing = false
        override val keyLife: KeyLife = KeyLife.Kept

        override fun seal(
            text: String,
            context: String,
        ): String = if (failing) throw IllegalStateException("key unavailable") else marking.seal(text, context)

        override fun open(
            sealed: String,
            context: String,
        ): String? = if (failing) throw IllegalStateException("key unavailable") else marking.open(sealed, context)
    }

    private companion object {
        const val URL = "https://img.example.com/a.png"
    }
}
