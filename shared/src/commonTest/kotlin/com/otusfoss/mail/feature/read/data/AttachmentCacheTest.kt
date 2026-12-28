package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.files.DownloadFolder
import com.otusfoss.mail.core.files.InMemoryDownloadFolder
import kotlinx.coroutines.CompletableDeferred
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
class AttachmentCacheTest {
    private var now = 1_000L
    private val folder = InMemoryDownloadFolder { now }
    private val server = FakeAttachmentServer()

    private fun retention(budgetBytes: Long = 1_000) = AttachmentRetention(folder, budgetBytes)

    private fun cache(budgetBytes: Long = 1_000) = AttachmentCache(server, folder, retention(budgetBytes))

    @Test
    fun aFileStreamsToTheDeviceOnceWithProgress() =
        runTest {
            val cache = cache()
            val progress = mutableListOf<Long>()

            val stored = assertNotNull(cache.fetch(ada, report) { progress += it })
            cache.fetch(ada, report)

            assertEquals(listOf(4L, 8L, 10L), progress)
            assertEquals(10, stored.size)
            assertEquals("report.pdf", stored.name)
            assertEquals(1, server.streams)
            assertContentEquals(server.bytes(report), folder.read(report.storedKey(ada.location.accountId)))
        }

    @Test
    fun aFailedOrOversizedDownloadLeavesNothingAndIsTriedAgain() =
        runTest {
            val cache = cache()
            server.failing = true
            assertNull(cache.fetch(ada, report))
            server.failing = false
            server.extra = 1
            assertNull(cache.fetch(ada, report))
            server.extra = -8
            assertNull(cache.fetch(ada, report), "A short answer is not the whole file")
            assertTrue(folder.entries().isEmpty())

            server.extra = 0
            assertNotNull(cache.fetch(ada, report))
            assertEquals(4, server.streams)
        }

    @Test
    fun aFileWithoutASizeStopsAtTheBudget() =
        runTest {
            val cache = cache()
            server.extra = 1_001
            assertNull(cache.fetch(ada, unsized))
            assertTrue(folder.entries().isEmpty())

            server.extra = 5
            assertEquals(5, assertNotNull(cache.fetch(ada, unsized)).size)
        }

    @Test
    fun cancellingADownloadLeavesNothing() =
        runTest {
            val cache = cache()
            server.stall = true
            val download = launch { cache.fetch(ada, report) }
            runCurrent()
            download.cancel()
            download.join()

            assertTrue(folder.entries().isEmpty())
        }

    @Test
    fun twoCallersOfOneFileDownloadItOnce() =
        runTest {
            val cache = cache()
            server.gate = CompletableDeferred()
            val thumbnail = async { cache.fetchForThumbnail(ada, photo) }
            val opened = async { cache.fetch(ada, photo) }
            runCurrent()
            server.gate?.complete(Unit)

            assertNotNull(thumbnail.await())
            assertNotNull(opened.await())
            assertEquals(1, server.streams)
        }

    @Test
    fun keptFilesStayWhileTheLeastRecentlyUsedGoOverTheBudget() =
        runTest {
            val cache = cache(budgetBytes = 15)
            assertTrue(assertNotNull(cache.keep(ada, report)).kept)
            listOf(photo, notes, slides).forEach { file ->
                now += 1
                cache.fetch(ada, file)
            }

            // Photo, 6 bytes, went once Notes and Slides came to 7 + 8 = 15 bytes.
            assertTrue(cache.isKept(ada, report))
            assertEquals(setOf(10L, 7L, 8L), folder.entries().map { it.bytes }.toSet())
        }

    @Test
    fun aFileMarkedWhileTheBudgetIsBeingFittedStays() =
        runTest {
            cache().fetch(ada, report)
            val key = report.storedKey("ada")
            // The mark lands after the listing that picked the file, as a tap on Keep offline can.
            val marking =
                object : DownloadFolder by folder {
                    override suspend fun entries() = folder.entries().also { folder.setKept(key, kept = true) }
                }

            assertTrue(AttachmentRetention(marking, budgetBytes = 0).trim(unusedBeforeMillis = 2_000))

            assertNotNull(folder.find(key))
        }

    @Test
    fun trimmingDropsUnkeptFilesUnusedForAWhile() =
        runTest {
            val cache = cache()
            cache.keep(ada, report)
            cache.fetch(ada, photo)
            now = 5_000
            cache.fetch(ada, notes)

            assertTrue(retention().trim(unusedBeforeMillis = 2_000))

            assertEquals(setOf(10L, 7L), folder.entries().map { it.bytes }.toSet())
            assertTrue(cache.isKept(ada, report))
        }

    @Test
    fun removingAKeptFileDeletesItAndAnotherLoginKeepsItsOwn() =
        runTest {
            val cache = cache()
            cache.keep(ada, report)
            cache.keep(bob, report)

            assertTrue(cache.remove(ada, report))
            assertFalse(cache.isKept(ada, report))
            retention().forget("bob")

            assertTrue(folder.entries().isEmpty())
            assertEquals(2, server.streams)
        }
}
