package com.otusfoss.mail

import com.otusfoss.mail.core.files.DownloadFolderException
import com.otusfoss.mail.core.files.FileDownloadFolder
import com.otusfoss.mail.core.files.StoredKey
import com.otusfoss.mail.core.files.TransferInterruptedException
import com.otusfoss.mail.core.files.write
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileDownloadFolderTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val key = StoredKey("ada", "report")

    private fun folder() = FileDownloadFolder(File(temporary.root, "attachments").absolutePath)

    @Test
    fun aKeptFileIsFoundAgainByTheNextProcess() =
        runBlocking {
            val pieces = listOf(byteArrayOf(1, 2), byteArrayOf(3))
            val written = folder().write(key, "Q3 report.pdf") { append -> pieces.forEach { append(it) } }
            assertTrue(folder().setKept(key, kept = true))

            val found = folder().find(key)!!
            assertEquals(written.path, found.path)
            assertTrue(found.path.endsWith("/ada/report/Q3 report.pdf"))
            assertEquals(3, found.bytes)
            assertTrue(found.kept)
            assertArrayEquals(byteArrayOf(1, 2, 3), folder().read(key))
        }

    @Test
    fun aFailedWriteLeavesThePreviousFileAndNoPartOfItself() =
        runBlocking {
            val folder = folder()
            folder.write(key, "report.pdf") { append -> append(byteArrayOf(1)) }
            folder.setKept(key, kept = true)

            assertThrows(IllegalStateException::class.java) {
                runBlocking {
                    folder.write(key, "report.pdf") { append ->
                        append(byteArrayOf(9, 9))
                        error("connection lost")
                    }
                }
            }

            val left = File(temporary.root, "attachments/ada/report").list()!!.toSet()
            assertEquals(setOf("report.pdf", ".kept"), left)
            assertArrayEquals(byteArrayOf(1), folder.read(key))
        }

    @Test
    fun anInterruptedTransferContinuesWhereItStopped() =
        runBlocking {
            interrupt(byteArrayOf(1, 2))
            assertNull(folder().find(key))
            assertTrue(folder().entries().isEmpty())
            assertEquals(listOf(key to 2L), folder().parts().map { it.key to it.bytes })
            interrupt()
            interrupt(byteArrayOf(3))

            val stored =
                folder().resume(key, "report.pdf") { file ->
                    assertEquals(3, file.bytes)
                    file.append(byteArrayOf(4))
                }

            assertEquals(4, stored.bytes)
            assertArrayEquals(byteArrayOf(1, 2, 3, 4), folder().read(key))
            assertEquals(listOf("report.pdf"), filesOfKey())
        }

    @Test
    fun aRestartedTransferHasNoneOfTheOldBytes() =
        runBlocking {
            interrupt(byteArrayOf(1, 2, 3))
            folder().resume(key, "report.pdf") { file ->
                file.restart()
                file.append(byteArrayOf(9))
            }
            assertArrayEquals(byteArrayOf(9), folder().read(key))
        }

    @Test
    fun whatAKilledProcessLeftNeverContinues() =
        runBlocking {
            val folder = File(temporary.root, "attachments/ada/report").apply { mkdirs() }
            File(folder, ".partial").writeBytes(byteArrayOf(7, 7))
            folder().resume(key, "report.pdf") { file ->
                assertEquals(0, file.bytes)
                file.append(byteArrayOf(1))
            }
            assertArrayEquals(byteArrayOf(1), folder().read(key))
        }

    @Test
    fun aCancelOrAnotherFailureDropsAnInterruptedTransfer() =
        runBlocking {
            interrupt(byteArrayOf(1))
            assertThrows(DownloadFolderException::class.java) {
                runBlocking { folder().resume(key, "report.pdf") { throw DownloadFolderException("disk full") } }
            }
            assertTrue(filesOfKey().isEmpty())

            // OkHttp reports a canceled call as a broken one.
            assertThrows(Exception::class.java) {
                runBlocking {
                    folder().resume(key, "report.pdf") { file ->
                        file.append(byteArrayOf(1))
                        currentCoroutineContext().cancel()
                        throw TransferInterruptedException()
                    }
                }
            }
            assertTrue(filesOfKey().isEmpty())
        }

    @Test
    fun cleaningAndDeletingDropInterruptedTransfers() =
        runBlocking {
            val drops =
                listOf<suspend FileDownloadFolder.() -> Unit>(
                    { dropUnfinished() },
                    { deletePart(key) },
                    { delete(key) },
                    { deleteGroup(key.group) },
                )
            drops.forEach { drop ->
                interrupt(byteArrayOf(1))
                folder().drop()
                assertTrue(folder().parts().isEmpty())
                assertTrue(filesOfKey().isEmpty())
            }
        }

    private fun interrupt(vararg pieces: ByteArray) {
        assertThrows(TransferInterruptedException::class.java) {
            runBlocking {
                folder().resume(key, "report.pdf") { file ->
                    pieces.forEach { file.append(it) }
                    throw TransferInterruptedException()
                }
            }
        }
    }

    private fun filesOfKey() = File(temporary.root, "attachments/ada/report").list().orEmpty().toList()

    @Test
    fun aSendersNameCannotLeaveItsFolderOrHideAsAMark() =
        runBlocking {
            val stored = folder().write(key, "../../.kept") { append -> append(byteArrayOf(1)) }

            assertTrue(stored.path.endsWith("/ada/report/_.._.kept"))
            assertFalse(stored.kept)
        }

    @Test
    fun cleaningDropsPartialFilesAndForgettingAGroupDropsItsFiles() =
        runBlocking {
            val folder = folder()
            folder.write(key, "report.pdf") { append -> append(byteArrayOf(1)) }
            folder.write(StoredKey("bob", "photo"), "photo.jpg") { append -> append(byteArrayOf(2)) }
            val stale = File(temporary.root, "attachments/ada/notes").apply { mkdirs() }
            File(stale, ".partial").writeBytes(byteArrayOf(3))

            folder.dropUnfinished()
            folder.deleteGroup("bob")

            assertFalse(stale.exists())
            assertEquals(listOf(key), folder.entries().map { it.key })
            assertNull(folder.find(StoredKey("bob", "photo")))
        }

    @Test
    fun anUnwritableFolderIsReportedAsAStorageFailure() {
        val blocked = File(temporary.root, "attachments").apply { writeBytes(byteArrayOf()) }
        assertThrows(DownloadFolderException::class.java) {
            runBlocking {
                FileDownloadFolder(blocked.absolutePath)
                    .write(key, "report.pdf") { append -> append(byteArrayOf(1)) }
            }
        }
    }
}
