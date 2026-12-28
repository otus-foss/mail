package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.files.InMemoryDownloadFolder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AttachmentResumeTest {
    private var now = 1_000L
    private val folder = InMemoryDownloadFolder { now }
    private val server = FakeAttachmentServer()
    private val retention = AttachmentRetention(folder, budgetBytes = 15)
    private val cache = AttachmentCache(server, folder, retention)

    private suspend fun breakOff(pieces: Int = 1) {
        server.breaksAfter = pieces
        assertNull(cache.fetch(ada, report))
        server.breaksAfter = Int.MAX_VALUE
    }

    @Test
    fun aBrokenDownloadContinuesAndIsNoFileUntilThen() =
        runTest {
            breakOff()
            assertTrue(folder.entries().isEmpty())
            assertFalse(cache.isKept(ada, report))

            val progress = mutableListOf<Long>()
            assertEquals(10, assertNotNull(cache.fetch(ada, report) { progress += it }).size)

            assertEquals(listOf(0L, 4L), server.starts)
            assertEquals(listOf(8L, 10L), progress)
            assertContentEquals(server.bytes(report), folder.read(folder.entries().single().key))
            assertTrue(folder.parts().isEmpty())
        }

    @Test
    fun aPartOutlivesTriesThatReachNoServer() =
        runTest {
            breakOff()
            server.failing = true
            repeat(3) { assertNull(cache.fetch(ada, report)) }
            server.failing = false
            breakOff()

            assertNotNull(cache.fetch(ada, report))
            assertEquals(listOf(0L, 4L, 8L), server.starts)
        }

    @Test
    fun aServerWithoutRangesSendsTheWholeFileAgain() =
        runTest {
            breakOff()
            server.ignoresRanges = true

            assertNotNull(cache.fetch(ada, report))
            assertContentEquals(server.bytes(report), folder.read(folder.entries().single().key))
        }

    @Test
    fun anotherLoginStartsItsOwnDownload() =
        runTest {
            breakOff()
            assertNotNull(cache.fetch(bob, report))
            assertEquals(listOf(0L, 0L), server.starts)
        }

    @Test
    fun cancelingOrRemovingDropsThePart() =
        runTest {
            breakOff()
            server.stall = true
            val download = launch { cache.fetch(ada, report) }
            runCurrent()
            download.cancel()
            download.join()
            assertTrue(folder.parts().isEmpty())

            server.stall = false
            breakOff()
            assertTrue(cache.remove(ada, report))
            assertTrue(folder.parts().isEmpty())
        }

    @Test
    fun removingTheAccountOrTheNextStartDropsParts() =
        runTest {
            breakOff()
            retention.forget("bob")
            assertEquals(1, folder.parts().size)
            // Parts are stored under the hash of the login.
            retention.removing("ada")
            assertTrue(folder.parts().isEmpty())

            breakOff()
            assertTrue(retention.trim(unusedBeforeMillis = 0))
            assertTrue(folder.parts().isEmpty())
        }

    @Test
    fun tooManyBytesDropThePart() =
        runTest {
            breakOff()
            server.extra = 1
            assertNull(cache.fetch(ada, report))
            assertTrue(folder.parts().isEmpty())
        }

    @Test
    fun aFileWithoutASizeNeverContinues() =
        runTest {
            server.extra = 8
            server.breaksAfter = 1
            assertNull(cache.fetch(ada, unsized))
            assertTrue(folder.parts().isEmpty())
        }

    @Test
    fun partsAreInTheBudgetWithTheOtherUnkeptFiles() =
        runTest {
            breakOff()
            now += 1
            cache.fetch(ada, notes)
            assertEquals(1, folder.parts().size)

            // The part's 4 bytes go once Notes and Slides come to 7 + 8 = 15 bytes.
            now += 1
            cache.fetch(ada, slides)
            assertTrue(folder.parts().isEmpty())
            assertEquals(setOf(7L, 8L), folder.entries().map { it.bytes }.toSet())

            now += 1
            breakOff(pieces = 2)
            assertEquals(8, folder.parts().single().bytes)
            assertTrue(folder.entries().isEmpty())
        }

    @Test
    fun twoCallersContinueOneDownloadTogether() =
        runTest {
            breakOff()
            val callers = List(2) { async { cache.fetch(ada, report) } }

            callers.forEach { assertNotNull(it.await()) }
            assertEquals(listOf(0L, 4L), server.starts)
        }
}
